# 把本目录下的 *.yaml 推到 Nacos 配置中心（开发文档 21.1）
#   dataId    = 文件名，例如 order-service.yaml（和服务 yml 里 spring.config.import: nacos:${spring.application.name}.yaml 对应）
#   group     = DELIVERY_GROUP（服务 yml 里 spring.cloud.nacos.config.group）
#   namespace = public
# 服务不用重启：Nacos 推送变更 → Spring Cloud 刷新环境 → 重新绑定 @ConfigurationProperties（OrderProperties、DispatchProperties）
#
# 用法：powershell -ExecutionPolicy Bypass -File nacos-config\publish.ps1 [-Nacos http://127.0.0.1:8848] [-Namespace public]
param(
    [string]$Nacos = $(if ($env:NACOS_ADDR) { "http://$($env:NACOS_ADDR)" } else { "http://127.0.0.1:8848" }),
    [string]$Namespace = $(if ($env:NACOS_NAMESPACE) { $env:NACOS_NAMESPACE } else { "public" }),
    [string]$Group = "DELIVERY_GROUP"
)

$ErrorActionPreference = "Stop"
Add-Type -AssemblyName System.Web

Get-ChildItem -Path $PSScriptRoot -Filter *.yaml | ForEach-Object {
    $dataId = $_.Name
    $content = [System.IO.File]::ReadAllText($_.FullName, [System.Text.Encoding]::UTF8)

    $form = "dataId=$([System.Web.HttpUtility]::UrlEncode($dataId))" +
            "&groupName=$([System.Web.HttpUtility]::UrlEncode($Group))" +
            "&namespaceId=$([System.Web.HttpUtility]::UrlEncode($Namespace))" +
            "&type=yaml" +
            "&content=$([System.Web.HttpUtility]::UrlEncode($content))"

    $resp = Invoke-RestMethod -Method Post -Uri "$Nacos/nacos/v3/admin/cs/config" `
        -ContentType "application/x-www-form-urlencoded; charset=UTF-8" -Body $form
    if ($resp.code -ne 0) { throw "推送 $dataId 失败：$($resp | ConvertTo-Json -Compress)" }
    Write-Host "已推送 $Namespace/$Group/$dataId"
}
