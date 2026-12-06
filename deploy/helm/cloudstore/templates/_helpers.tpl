{{- define "cloudstore.labels" -}}
app.kubernetes.io/part-of: cloudstore
app.kubernetes.io/managed-by: {{ .Release.Service }}
helm.sh/chart: {{ .Chart.Name }}-{{ .Chart.Version }}
{{- end }}

{{- define "cloudstore.selector" -}}
app.kubernetes.io/name: {{ . }}
{{- end }}

{{/* Service settings merged over chart-wide defaults. */}}
{{- define "cloudstore.svc" -}}
{{- $merged := mustMergeOverwrite (deepCopy .root.Values.defaults) (deepCopy .svc) -}}
{{- toYaml $merged -}}
{{- end }}

{{- define "cloudstore.image" -}}
{{- $r := .root.Values.image -}}
{{- if $r.registry }}{{ $r.registry }}/{{ end }}{{ $r.repositoryPrefix }}/{{ .name }}:{{ $r.tag }}
{{- end }}
