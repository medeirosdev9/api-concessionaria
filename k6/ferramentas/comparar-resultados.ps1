<#
.SYNOPSIS
    Gera tabelas comparativas (Markdown) a partir dos resumos exportados pelo k6 e dos CSVs de recursos.

.DESCRIPTION
    Lê k6/resultados/<teste>-summary.json (formato de --summary-export) e <teste>-recursos.csv.
    Métricas da carga principal usam o filtro {fase:carga}; a vazão da carga principal é calculada
    como requisições {fase:carga} / duração planejada do cenário.
    Observação: em --summary-export, o valor "false" em um threshold significa "não violado" (aprovado).

.EXAMPLE
    .\k6\ferramentas\comparar-resultados.ps1
#>
$raiz = Resolve-Path (Join-Path $PSScriptRoot '..\..')
$pasta = Join-Path $raiz 'k6\resultados'
$cultura = [Globalization.CultureInfo]::GetCultureInfo('pt-BR')

$testes = [ordered]@{
    'smoke'        = @{ Nome = 'Smoke'; Duracao = 30; VUs = '1' }
    'average-load' = @{ Nome = 'Average Load'; Duracao = 180; VUs = '0 → 20 → 0' }
    'stress'       = @{ Nome = 'Stress'; Duracao = 300; VUs = '0 → 20 → 50 → 100 → 0' }
}

function Format-Ms($valor) { if ($null -eq $valor) { return '—' } return $valor.ToString('0.00', $cultura) + ' ms' }
function Format-Pct($valor) { if ($null -eq $valor) { return '—' } return ($valor * 100).ToString('0.00', $cultura) + '%' }
function Format-Num($valor, $casas = 0) { if ($null -eq $valor) { return '—' } return $valor.ToString("N$casas", $cultura) }

$dados = [ordered]@{}
foreach ($chave in $testes.Keys) {
    $arquivo = Join-Path $pasta "$chave-summary.json"
    if (-not (Test-Path $arquivo)) { continue }
    $m = (Get-Content $arquivo -Raw -Encoding utf8 | ConvertFrom-Json).metrics
    $dados[$chave] = $m
}

$linhas = @(
    @('VUs (estágios)', { param($m, $t) $t.VUs }),
    @('Duração do cenário', { param($m, $t) "$($t.Duracao) s" }),
    @('Iterações', { param($m, $t) Format-Num $m.iterations.count }),
    @('VUs máximos', { param($m, $t) Format-Num $m.vus.max }),
    @('Requisições (carga)', { param($m, $t) Format-Num $m.'http_req_duration{fase:carga}'.count }),
    @('Requisições (total, com preparação)', { param($m, $t) Format-Num $m.http_reqs.count }),
    @('Req/s (carga / duração do cenário)', { param($m, $t) Format-Num ($m.'http_req_duration{fase:carga}'.count / $t.Duracao) 2 }),
    @('Req/s (k6, duração total)', { param($m, $t) Format-Num $m.http_reqs.rate 2 }),
    @('Média', { param($m, $t) Format-Ms $m.'http_req_duration{fase:carga}'.avg }),
    @('Mínimo', { param($m, $t) Format-Ms $m.'http_req_duration{fase:carga}'.min }),
    @('Mediana', { param($m, $t) Format-Ms $m.'http_req_duration{fase:carga}'.med }),
    @('p90', { param($m, $t) Format-Ms $m.'http_req_duration{fase:carga}'.'p(90)' }),
    @('p95', { param($m, $t) Format-Ms $m.'http_req_duration{fase:carga}'.'p(95)' }),
    @('p99', { param($m, $t) Format-Ms $m.'http_req_duration{fase:carga}'.'p(99)' }),
    @('Máximo', { param($m, $t) Format-Ms $m.'http_req_duration{fase:carga}'.max }),
    @('Taxa de falhas HTTP', { param($m, $t) Format-Pct $m.'http_req_failed{fase:carga}'.value }),
    @('Checks aprovados', { param($m, $t) "$(Format-Num $m.'checks{fase:carga}'.passes) / $(Format-Num ($m.'checks{fase:carga}'.passes + $m.'checks{fase:carga}'.fails)) ($(Format-Pct $m.'checks{fase:carga}'.value))" }),
    @('Fluxos completos', { param($m, $t) Format-Num $m.fluxos_completos.count }),
    @('Fluxos interrompidos', { param($m, $t) if ($m.fluxos_interrompidos) { Format-Num $m.fluxos_interrompidos.count } else { '0' } })
)

$cabecalho = '| Métrica | ' + (($dados.Keys | ForEach-Object { $testes[$_].Nome }) -join ' | ') + ' |'
$separador = '|---|' + (($dados.Keys | ForEach-Object { '---' }) -join '|') + '|'
"### Métricas da carga principal`n"
$cabecalho; $separador
foreach ($linha in $linhas) {
    '| ' + $linha[0] + ' | ' + (($dados.Keys | ForEach-Object { & $linha[1] $dados[$_] $testes[$_] }) -join ' | ') + ' |'
}

"`n### Thresholds (✓ aprovado / ✗ reprovado)`n"
$cabecalho; $separador
$regras = [ordered]@{}
foreach ($chave in $dados.Keys) {
    foreach ($metrica in $dados[$chave].PSObject.Properties) {
        if ($metrica.Value.thresholds) {
            foreach ($regra in $metrica.Value.thresholds.PSObject.Properties) { $regras["$($metrica.Name): $($regra.Name)"] = $true }
        }
    }
}
foreach ($regra in $regras.Keys) {
    $metrica, $condicao = $regra -split ': ', 2
    $celulas = foreach ($chave in $dados.Keys) {
        $t = $dados[$chave].$metrica.thresholds
        if ($t -and ($t.PSObject.Properties.Name -contains $condicao)) { if ($t.$condicao) { '✗' } else { '✓' } } else { '—' }
    }
    "| ``$metrica``: ``$condicao`` | " + ($celulas -join ' | ') + ' |'
}

"`n### p95 por operação (carga principal)`n"
$cabecalho; $separador
foreach ($op in 'cadastrar', 'listar', 'buscar', 'buscar_inicial', 'atualizar', 'excluir') {
    "| $op | " + (($dados.Keys | ForEach-Object { Format-Ms $dados[$_]."duracao_$op".'p(95)' }) -join ' | ') + ' |'
}

"`n### Recursos do computador (amostras a cada 2 s)`n"
$cabecalho; $separador
$recursos = [ordered]@{}
foreach ($chave in $dados.Keys) {
    $csv = Join-Path $pasta "$chave-recursos.csv"
    $recursos[$chave] = if (Test-Path $csv) { Import-Csv $csv | Where-Object { $_.momento -notlike '#*' } } else { @() }
}
foreach ($col in @(@('cpu_total_pct', 'CPU total (%)'), @('memoria_uso_pct', 'Memória do sistema em uso (%)'),
        @('api_cpu_pct', 'CPU da API (%)'), @('api_memoria_mb', 'Memória da API (MB)'),
        @('k6_cpu_pct', 'CPU do k6 (%)'), @('k6_memoria_mb', 'Memória do k6 (MB)'))) {
    $celulas = foreach ($chave in $dados.Keys) {
        $v = $recursos[$chave] | Where-Object { $_.($col[0]) -ne '' } | ForEach-Object { [double]::Parse($_.($col[0]), [Globalization.CultureInfo]::InvariantCulture) } | Measure-Object -Average -Maximum
        if ($v.Count -eq 0) { '—' } else { "méd. $($v.Average.ToString('0.0', $cultura)) / máx. $($v.Maximum.ToString('0.0', $cultura))" }
    }
    "| $($col[1]) | " + ($celulas -join ' | ') + ' |'
}
