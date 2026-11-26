<#
.SYNOPSIS
    Executa um teste de carga em condições equivalentes (Windows / PowerShell).

.DESCRIPTION
    1. Verifica o JAR compilado e a disponibilidade da porta 8080.
    2. Inicia uma instância nova da API (H2 em memória vazio) e aguarda a disponibilidade.
    3. Inicia o monitor de CPU e memória.
    4. Executa o k6 somente contra http://127.0.0.1:8080, sem envio de estatísticas de uso.
    5. Encerra o monitor e a API e grava as evidências em k6/resultados.

.EXAMPLE
    .\k6\ferramentas\executar-teste.ps1 -Teste smoke
    .\k6\ferramentas\executar-teste.ps1 -Teste average-load
    .\k6\ferramentas\executar-teste.ps1 -Teste stress
#>
param(
    [Parameter(Mandatory = $true)][ValidateSet('smoke', 'average-load', 'stress')][string]$Teste
)

$ErrorActionPreference = 'Stop'
$raiz = Resolve-Path (Join-Path $PSScriptRoot '..\..')
Set-Location $raiz

$jar = 'target\api-concessionaria-0.0.1-SNAPSHOT.jar'
$resultados = 'k6\resultados'
$baseUrl = 'http://127.0.0.1:8080'
New-Item -ItemType Directory -Force $resultados | Out-Null

if (-not (Test-Path $jar)) { throw "JAR não encontrado. Execute antes: .\mvnw.cmd -B -ntp clean verify" }
if (Get-NetTCPConnection -LocalPort 8080 -State Listen -ErrorAction SilentlyContinue) {
    throw 'A porta 8080 já está em uso. Encerre o processo que a utiliza antes do teste.'
}

$terminal = "$resultados\$Teste-terminal.txt"
$resumo = "$resultados\$Teste-summary.json"
$relatorio = "$resultados\$Teste-report.html"
$recursos = "$resultados\$Teste-recursos.csv"
$logApi = "target\k6-api-$Teste.log"          # fora do controle de versão (contém caminhos locais)
$controle = "target\k6-monitor-$Teste.ativo"

# 1. API nova, com o banco H2 em memória vazio
$api = Start-Process -FilePath 'java' -ArgumentList '-jar', $jar -RedirectStandardOutput $logApi `
    -RedirectStandardError "$logApi.err" -PassThru -WindowStyle Hidden
try {
    $pronta = $false
    for ($i = 0; $i -lt 90 -and -not $pronta; $i++) {
        Start-Sleep -Seconds 1
        try { $pronta = (Invoke-WebRequest "$baseUrl/api/veiculos" -UseBasicParsing -TimeoutSec 2).StatusCode -eq 200 } catch { }
    }
    if (-not $pronta) { throw 'A API não respondeu em 90 segundos.' }

    # 2. Monitor de recursos
    New-Item -ItemType File -Force $controle | Out-Null
    $monitor = Start-Process -FilePath 'powershell' -WindowStyle Hidden -PassThru -ArgumentList @(
        '-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', "`"$PSScriptRoot\monitorar-recursos.ps1`"",
        '-PidApi', $api.Id, '-Saida', "`"$recursos`"", '-ArquivoControle', "`"$controle`"")

    # 3. k6 (dashboard local exportado em HTML, escutando somente em 127.0.0.1)
    $env:K6_WEB_DASHBOARD = 'true'
    $env:K6_WEB_DASHBOARD_HOST = '127.0.0.1'
    $env:K6_WEB_DASHBOARD_OPEN = 'false'
    $env:K6_WEB_DASHBOARD_EXPORT = $relatorio
    $comando = "k6 run --no-usage-report --no-color -q --summary-mode=full --summary-export $resumo -e BASE_URL=$baseUrl k6/$Teste-test.js"

    $versaoK6 = (k6 version) -join ' '
    $versaoJava = (cmd /c 'java -version 2>&1' | Select-Object -First 1)
    $inicio = Get-Date
    @(
        "# Teste: $Teste",
        "# Início: $($inicio.ToString('yyyy-MM-dd HH:mm:ss zzz'))",
        "# Comando: $comando",
        "# k6: $versaoK6",
        "# Java: $versaoJava",
        '# ----------------------------------------------------------------------------------------'
    ) | Out-File -FilePath $terminal -Encoding utf8

    cmd /c "$comando >> `"$terminal`" 2>&1"
    $codigoK6 = $LASTEXITCODE
    "# Fim: $((Get-Date).ToString('yyyy-MM-dd HH:mm:ss zzz')) | código de saída do k6: $codigoK6" |
        Out-File -FilePath $terminal -Append -Encoding utf8

    # O relatório HTML guarda o caminho absoluto do script (pode expor o usuário do sistema)
    if (Test-Path $relatorio) { & "$PSScriptRoot\anonimizar-relatorio.ps1" -Arquivo $relatorio }
}
finally {
    Remove-Item $controle -ErrorAction SilentlyContinue
    if ($monitor) { $monitor.WaitForExit(10000) | Out-Null }
    if ($api) { Stop-Process -Id $api.Id -Confirm:$false -ErrorAction SilentlyContinue }
    Remove-Item Env:K6_WEB_DASHBOARD* -ErrorAction SilentlyContinue
}

Get-Content $terminal -Encoding utf8
Write-Host "`nEvidências: $terminal, $resumo, $relatorio, $recursos (código de saída do k6: $codigoK6)"
exit $codigoK6
