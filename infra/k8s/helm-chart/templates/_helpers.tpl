{{/*
通用 Helper 模板
*/}}

{{/* 生成全限定应用名称 */}}
{{- define "agentcraft.fullname" -}}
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

{{/* 生成 Chart 名称和版本标签 */}}
{{- define "agentcraft.chart" -}}
{{- printf "%s-%s" .Chart.Name .Chart.Version | replace "+" "_" | trunc 63 | trimSuffix "-" }}
{{- end }}

{{/* 通用标签 */}}
{{- define "agentcraft.labels" -}}
helm.sh/chart: {{ include "agentcraft.chart" . }}
{{ include "agentcraft.selectorLabels" . }}
{{- if .Chart.AppVersion }}
app.kubernetes.io/version: {{ .Chart.AppVersion | quote }}
{{- end }}
app.kubernetes.io/managed-by: {{ .Release.Service }}
{{- end }}

{{/* 选择器标签 */}}
{{- define "agentcraft.selectorLabels" -}}
app.kubernetes.io/name: {{ include "agentcraft.fullname" . }}
app.kubernetes.io/instance: {{ .Release.Name }}
{{- end }}

{{/* 服务账户名称 */}}
{{- define "agentcraft.serviceAccountName" -}}
{{- if .Values.serviceAccount.create }}
{{- default (include "agentcraft.fullname" .) .Values.serviceAccount.name }}
{{- else }}
{{- default "default" .Values.serviceAccount.name }}
{{- end }}
{{- end }}

{{/* 后端名称 */}}
{{- define "agentcraft.backend.name" -}}
{{- printf "%s-backend" (include "agentcraft.fullname" .) | trunc 63 | trimSuffix "-" }}
{{- end }}

{{/* Worker 名称 */}}
{{- define "agentcraft.worker.name" -}}
{{- printf "%s-worker" (include "agentcraft.fullname" .) | trunc 63 | trimSuffix "-" }}
{{- end }}
