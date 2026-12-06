#!/usr/bin/env bash
# Creates a complete environment from nothing:
#   1. Terraform: VPC, EC2 nodes, IAM, S3 bucket
#   2. Ansible:   Kubernetes cluster, add-ons (ALB controller, metrics,
#                 monitoring), CloudStore via Helm
#   3. Smoke test through the ALB
#
#   scripts/bootstrap-env.sh staging
#   scripts/bootstrap-env.sh prod --destroy
set -euo pipefail

env=${1:?usage: bootstrap-env.sh <staging|prod> [--destroy]}
root=$(cd "$(dirname "$0")/.." && pwd)
tf="$root/deploy/terraform"
ans="$root/deploy/ansible"
start=$(date +%s)

log() { printf '\n==> %s (%ss)\n' "$*" "$(( $(date +%s) - start ))"; }

if [[ ${2:-} == "--destroy" ]]; then
  terraform -chdir="$tf" destroy -var-file="envs/$env.tfvars" -auto-approve
  exit 0
fi

log "terraform apply ($env)"
terraform -chdir="$tf" init -input=false -reconfigure \
  -backend-config="bucket=cloudstore-tfstate" \
  -backend-config="key=$env/terraform.tfstate" \
  -backend-config="region=us-west-2"
terraform -chdir="$tf" apply -input=false -auto-approve -var-file="envs/$env.tfvars"

log "writing inventory"
terraform -chdir="$tf" output -raw ansible_inventory > "$ans/inventories/$env/hosts.ini"
vpc_id=$(terraform -chdir="$tf" output -raw vpc_id)

log "waiting for SSH on all nodes"
ANSIBLE_CONFIG="$ans/ansible.cfg" ansible -i "$ans/inventories/$env/hosts.ini" k8s \
  -m ansible.builtin.wait_for_connection -a "timeout=300"

log "ansible: cluster and application"
ansible-galaxy collection install -r "$ans/requirements.yml" >/dev/null
ANSIBLE_CONFIG="$ans/ansible.cfg" ansible-playbook -i "$ans/inventories/$env/hosts.ini" "$ans/site.yml" \
  -e "vpc_id=$vpc_id" \
  ${VAULT_PASSWORD_FILE:+--vault-password-file "$VAULT_PASSWORD_FILE"}

log "smoke test through the load balancer"
cp_ip=$(terraform -chdir="$tf" output -raw control_plane_ip)
alb=$(ssh "ubuntu@$cp_ip" kubectl -n cloudstore get ingress cloudstore \
  -o jsonpath='{.status.loadBalancer.ingress[0].hostname}')
for _ in $(seq 1 30); do
  if curl -fsS "http://$alb/actuator/health/readiness" >/dev/null; then
    log "environment $env is up at http://$alb"
    exit 0
  fi
  sleep 10
done
echo "ALB did not become healthy" >&2
exit 1
