output "control_plane_ip" {
  value = aws_instance.control_plane.public_ip
}

output "worker_ips" {
  value = aws_instance.worker[*].public_ip
}

output "vpc_id" {
  value = aws_vpc.main.id
}

output "bucket" {
  value = aws_s3_bucket.files.bucket
}

# Consumed by scripts/bootstrap-env.sh to write the Ansible inventory.
output "ansible_inventory" {
  value = templatefile("${path.module}/inventory.tftpl", {
    control_plane = aws_instance.control_plane.public_ip
    workers       = aws_instance.worker[*].public_ip
  })
}
