<#
.SYNOPSIS
    Remove o caminho absoluto local do script de um relatório HTML exportado pelo dashboard do k6.

.DESCRIPTION
    O relatório HTML do k6 guarda, nos dados comprimidos (gzip + base64), o campo "scriptPath" com o
    caminho absoluto do script na máquina que executou o teste (o que pode expor o nome do usuário do
    sistema). Este utilitário substitui somente esse campo por um caminho relativo ao repositório
    (ex.: file:///k6/stress-test.js). Nenhuma métrica ou resultado é alterado.

.EXAMPLE
    .\k6\ferramentas\anonimizar-relatorio.ps1 -Arquivo k6\resultados\stress-report.html
#>
param([Parameter(Mandatory = $true)][string]$Arquivo)

$ErrorActionPreference = 'Stop'
$caminho = (Resolve-Path $Arquivo).Path
$html = [IO.File]::ReadAllText($caminho, [Text.UTF8Encoding]::new($false))

$padraoDados = '(<script id="data"[^>]*>\s*)([A-Za-z0-9+/=\s]+?)(\s*</script>)'
$bloco = [regex]::Match($html, $padraoDados)
if (-not $bloco.Success) { throw "Dados do relatório não encontrados em $Arquivo" }

# Descompacta os dados embutidos
$entrada = New-Object IO.MemoryStream(, [Convert]::FromBase64String(($bloco.Groups[2].Value -replace '\s', '')))
$leitor = New-Object IO.StreamReader((New-Object IO.Compression.GZipStream($entrada, [IO.Compression.CompressionMode]::Decompress)), [Text.Encoding]::UTF8)
$json = $leitor.ReadToEnd()
$leitor.Dispose()

# Substitui apenas o caminho absoluto do script por um caminho relativo à pasta k6
$jsonAnonimo = [regex]::Replace($json, '"scriptPath":"file:///[^"]*?/(k6/[^"/]+\.js)"', '"scriptPath":"file:///$1"')
if ($jsonAnonimo -eq $json) {
    Write-Host "Nenhum caminho absoluto encontrado em $Arquivo (já anonimizado)."
    return
}

# Recompacta e grava de volta, preservando todo o restante do HTML
$saida = New-Object IO.MemoryStream
$compactador = New-Object IO.Compression.GZipStream($saida, [IO.Compression.CompressionMode]::Compress)
$bytes = [Text.Encoding]::UTF8.GetBytes($jsonAnonimo)
$compactador.Write($bytes, 0, $bytes.Length)
$compactador.Dispose()
$base64 = [Convert]::ToBase64String($saida.ToArray())

$novoHtml = $html.Substring(0, $bloco.Groups[2].Index) + $base64 + $html.Substring($bloco.Groups[2].Index + $bloco.Groups[2].Length)
[IO.File]::WriteAllText($caminho, $novoHtml, [Text.UTF8Encoding]::new($false))
Write-Host "Caminho absoluto do script removido de $Arquivo."
