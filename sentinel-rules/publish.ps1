# 把本目录下的 Sentinel 规则推到 Nacos（开发文档 14.4）
#   dataId    = 文件名去掉 .json，例如 order-service-flow-rules
#   group     = SENTINEL_GROUP，和各服务 yml 里 spring.cloud.sentinel.datasource.*.nacos.group-id 一致
#   namespace = public（服务 yml 里 namespace 留空，Nacos 3 客户端和服务端都按 "public" 处理）
# 服务不用重启：Nacos 推送变更，Sentinel 客户端收到后整体替换内存里的同类规则
#
# 用的是 Nacos 3.x 的管理接口 /nacos/v3/admin/cs/config。开发环境关了鉴权（nacos.core.auth.admin.enabled=false），
# 生产开鉴权后要先登录拿 accessToken，再在请求头带上 accessToken
#
# 用法：powershell -ExecutionPolicy Bypass -File sentinel-rules\publish.ps1 [-Nacos http://127.0.0.1:8848] [-Namespace public]
param(
    [string]$Nacos = $(if ($env:NACOS_ADDR) { "http://$($env:NACOS_ADDR)" } else { "http://127.0.0.1:8848" }),
    [string]$Namespace = $(if ($env:NACOS_NAMESPACE) { $env:NACOS_NAMESPACE } else { "public" }),
    [string]$Group = "SENTINEL_GROUP"
)

$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Web

Get-ChildItem -Path $PSScriptRoot -Filter *.json | ForEach-Object {
    $dataId = $_.BaseName
    $content = [System.IO.File]::ReadAllText($_.FullName, [System.Text.Encoding]::UTF8)
    $null = $content | ConvertFrom-Json   # 先校验 JSON，格式错了直接报错，不推坏规则

    $form = "dataId=$([System.Web.HttpUtility]::UrlEncode($dataId))" +
            "&groupName=$([System.Web.HttpUtility]::UrlEncode($Group))" +
            "&namespaceId=$([System.Web.HttpUtility]::UrlEncode($Namespace))" +
            "&type=json" +
            "&content=$([System.Web.HttpUtility]::UrlEncode($content))"

    $resp = Invoke-RestMethod -Method Post -Uri "$Nacos/nacos/v3/admin/cs/config" `
        -ContentType "application/x-www-form-urlencoded; charset=UTF-8" -Body $form
    if ($resp.code -ne 0) { throw "推送 $dataId 失败：$($resp | ConvertTo-Json -Compress)" }
    Write-Host "已推送 $Namespace/$Group/$dataId"
}
