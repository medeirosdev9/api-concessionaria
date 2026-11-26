<#
.SYNOPSIS
    Registra o consumo de CPU e memória durante um teste de carga (Windows, sem privilégios administrativos).

.DESCRIPTION
    Amostra periodicamente a CPU total, a memória do sistema e o consumo dos processos da API (Java)
    e do k6, gravando um CSV. Executa enquanto o arquivo de controle existir.
    Proteção: se a memória livre ficar abaixo de 8% por 3 amostras seguidas, o k6 é interrompido
    para preservar a estabilidade do computador.
#>
param(
    [Parameter(Mandatory = $true)][int]$PidApi,
    [Parameter(Mandatory = $true)][string]$Saida,
    [Parameter(Mandatory = $true)][string]$ArquivoControle,
    [int]$IntervaloSegundos = 2
)

$nucleos = [Environment]::ProcessorCount

# CPU total via GetSystemTimes (kernel32): leitura instantânea, sem os contadores WMI de desempenho,
# cuja consulta pode levar vários segundos.
Add-Type -Namespace Monitor -Name Sistema -MemberDefinition @'
[DllImport("kernel32.dll")]
public static extern bool GetSystemTimes(out long ocioso, out long kernel, out long usuario);
'@
$tempoOcioso = 0L; $tempoKernel = 0L; $tempoUsuario = 0L
[void][Monitor.Sistema]::GetSystemTimes([ref]$tempoOcioso, [ref]$tempoKernel, [ref]$tempoUsuario)

function Get-CpuTotal {
    $ocioso = 0L; $kernel = 0L; $usuario = 0L
    [void][Monitor.Sistema]::GetSystemTimes([ref]$ocioso, [ref]$kernel, [ref]$usuario)
    # O tempo de kernel inclui o tempo ocioso.
    $total = ($kernel - $script:tempoKernel) + ($usuario - $script:tempoUsuario)
    $ativo = $total - ($ocioso - $script:tempoOcioso)
    $script:tempoOcioso = $ocioso; $script:tempoKernel = $kernel; $script:tempoUsuario = $usuario
    if ($total -le 0) { return 0.0 }
    return [Math]::Round($ativo / $total * 100, 1)
}
$cultura = [Globalization.CultureInfo]::InvariantCulture
"momento,cpu_total_pct,memoria_uso_pct,memoria_livre_mb,api_cpu_pct,api_memoria_mb,k6_cpu_pct,k6_memoria_mb" |
    Out-File -FilePath $Saida -Encoding utf8

$anterior = @{}
$criticas = 0

function Get-UsoProcesso([System.Diagnostics.Process]$processo, [string]$chave, [double]$segundos) {
    if ($null -eq $processo) { return @('', '') }
    $processo.Refresh()
    $cpuAtual = $processo.TotalProcessorTime.TotalSeconds
    $pct = ''
    if ($anterior.ContainsKey($chave)) {
        $pct = (($cpuAtual - $anterior[$chave]) / ($segundos * $nucleos) * 100).ToString('0.0', $cultura)
    }
    $anterior[$chave] = $cpuAtual
    return @($pct, ($processo.WorkingSet64 / 1MB).ToString('0', $cultura))
}

$api = Get-Process -Id $PidApi -ErrorAction SilentlyContinue
$relogio = [Diagnostics.Stopwatch]::StartNew()
$ultimo = 0.0

while (Test-Path $ArquivoControle) {
  try {
    $agora = $relogio.Elapsed.TotalSeconds
    $decorrido = [Math]::Max($agora - $ultimo, 0.001)
    $ultimo = $agora

    $cpuTotal = (Get-CpuTotal).ToString('0.0', $cultura)
    $so = Get-CimInstance Win32_OperatingSystem
    $livreMb = $so.FreePhysicalMemory / 1KB
    $usoPct = (1 - $so.FreePhysicalMemory / $so.TotalVisibleMemorySize) * 100

    $k6 = Get-Process -Name k6 -ErrorAction SilentlyContinue | Select-Object -First 1
    $usoApi = Get-UsoProcesso $api 'api' $decorrido
    $usoK6 = Get-UsoProcesso $k6 'k6' $decorrido

    ('{0},{1},{2},{3},{4},{5},{6},{7}' -f (Get-Date).ToString('yyyy-MM-ddTHH:mm:ss'), $cpuTotal,
        $usoPct.ToString('0.0', $cultura), $livreMb.ToString('0', $cultura),
        $usoApi[0], $usoApi[1], $usoK6[0], $usoK6[1]) | Out-File -FilePath $Saida -Append -Encoding utf8

    if ($usoPct -gt 92) { $criticas++ } else { $criticas = 0 }
    if ($criticas -ge 3 -and $null -ne $k6) {
        "# INTERROMPIDO: memória livre abaixo de 8% por 3 amostras seguidas; k6 encerrado por segurança." |
            Out-File -FilePath $Saida -Append -Encoding utf8
        Stop-Process -Id $k6.Id -Confirm:$false -ErrorAction SilentlyContinue
        $criticas = 0
    }
  }
  catch {
    "# ERRO no monitor: $($_.Exception.Message)" | Out-File -FilePath $Saida -Append -Encoding utf8
  }
  Start-Sleep -Seconds $IntervaloSegundos
}
