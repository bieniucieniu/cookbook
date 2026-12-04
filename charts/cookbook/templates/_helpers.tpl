{{- define "cookbook.name" -}}
{{- default .Chart.Name .Values.nameOverride | trunc 63 | trimSuffix "-" }}
{{- end }}

{{- define "cookbook.fullname" -}}
{{- if .Values.fullnameOverride }}
{{- .Values.fullnameOverride | trunc 63 | trimSuffix "-" }}
{{- else }}
{{- $name := default .Chart.Name .Values.nameOverride }}
{{- if contains $name .Release.Name }}
{{- .Release.Name | trunc 63 | trimSuffix "-" }}
{{- else }}
{{- printf "%s-%s" .Release.Name $name | trunc 63 | trimSuffix "-" }}
{{- end }}
{{- end }}
{{- end }}

{{- define "cookbook.labels" -}}
helm.sh/chart: {{ printf "%s-%s" .Chart.Name .Chart.Version | replace "+" "_" }}
app.kubernetes.io/name: {{ include "cookbook.name" . }}
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/version: {{ .Chart.AppVersion | quote }}
app.kubernetes.io/managed-by: {{ .Release.Service }}
{{- end }}

{{/* Usage: include "cookbook.selectorLabels" (dict "ctx" $ "component" "api") */}}
{{- define "cookbook.selectorLabels" -}}
app.kubernetes.io/name: {{ include "cookbook.name" .ctx }}
app.kubernetes.io/instance: {{ .ctx.Release.Name }}
app.kubernetes.io/component: {{ .component }}
{{- end }}

{{- define "cookbook.serviceAccountName" -}}
{{- if .Values.serviceAccount.create }}
{{- default (include "cookbook.fullname" .) .Values.serviceAccount.name }}
{{- else }}
{{- default "default" .Values.serviceAccount.name }}
{{- end }}
{{- end }}

{{- define "cookbook.api.fullname" -}}
{{- printf "%s-api" (include "cookbook.fullname" .) | trunc 63 | trimSuffix "-" }}
{{- end }}

{{- define "cookbook.web.fullname" -}}
{{- printf "%s-web" (include "cookbook.fullname" .) | trunc 63 | trimSuffix "-" }}
{{- end }}

{{- define "cookbook.api.secretName" -}}
{{- default (include "cookbook.api.fullname" .) .Values.api.existingSecret }}
{{- end }}

{{- define "cookbook.publicUrl" -}}
{{- if .Values.publicUrl }}
{{- .Values.publicUrl | trimSuffix "/" }}
{{- else if and .Values.ingress.enabled .Values.ingress.hosts }}
{{- printf "https://%s" (first .Values.ingress.hosts) }}
{{- else if and .Values.httpRoute.enabled .Values.httpRoute.hostnames }}
{{- printf "https://%s" (first .Values.httpRoute.hostnames) }}
{{- end }}
{{- end }}

{{/* Usage: include "cookbook.image" (dict "image" .Values.api.image "ctx" $) */}}
{{- define "cookbook.image" -}}
{{- $ref := printf "%s:%s" .image.repository (.image.tag | default .ctx.Chart.AppVersion) }}
{{- if .image.digest }}
{{- $digest := .image.digest | toString }}
{{- $ref = printf "%s@%s" $ref (ternary $digest (printf "sha256:%s" $digest) (hasPrefix "sha256:" $digest)) }}
{{- end }}
{{- $ref }}
{{- end }}

{{/* API env: values, with URLs derived from publicUrl where unset. */}}
{{- define "cookbook.api.env" -}}
{{- $url := include "cookbook.publicUrl" . }}
{{- $env := deepCopy .Values.api.env }}
{{- $_ := set $env "DATABASE_MIGRATIONS" (default "/app/db/migrations" $env.DATABASE_MIGRATIONS) }}
{{- if $url }}
{{- $_ := set $env "WORKOS_REDIRECT_URI" (default (printf "%s/api/v1/auth/callback" $url) $env.WORKOS_REDIRECT_URI) }}
{{- $_ := set $env "WORKOS_MOBILE_REDIRECT_URI" (default (printf "%s/api/v1/auth/mobile/callback" $url) $env.WORKOS_MOBILE_REDIRECT_URI) }}
{{- $_ := set $env "WORKOS_LOGOUT_RETURN_TO" (default (printf "%s/" $url) $env.WORKOS_LOGOUT_RETURN_TO) }}
{{- $_ := set $env "MCP_RESOURCE_URL" (default (printf "%s/api/v1/mcp" $url) $env.MCP_RESOURCE_URL) }}
{{- end }}
{{- range $k, $v := $env }}
{{- if not (eq (toString $v) "") }}
- name: {{ $k }}
  value: {{ $v | toString | quote }}
{{- end }}
{{- end }}
{{- end }}
