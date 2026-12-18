param(
    [Parameter(Mandatory=$true)][string]$InputCsv,
    [string]$BaseUrl = 'http://localhost:8080',
    [string]$OutputDirectory = './data/evaluations'
)
$ErrorActionPreference = 'Stop'
# CSV: queryId,questionId,corpusId,strategy,split. Só queryId é obrigatório.
$rows = @(Import-Csv -LiteralPath $InputCsv)
if (!$rows.Count) { throw 'CSV vazio' }
foreach ($row in $rows) {
    $parsedId = [guid]::Empty
    if (![guid]::TryParse($row.queryId, [ref]$parsedId)) { throw "queryId inválido: $($row.queryId)" }
}
if (@($rows.queryId | Select-Object -Unique).Count -ne $rows.Count) { throw 'queryId duplicado no CSV' }
New-Item -ItemType Directory -Path $OutputDirectory -Force | Out-Null
$runName = (Get-Date -Format 'yyyyMMdd-HHmmss') + '-' + [guid]::NewGuid().ToString('N').Substring(0,8)
$jsonPath = Join-Path $OutputDirectory "$runName.jsonl"
$csvPath = Join-Path $OutputDirectory "$runName.csv"
foreach ($row in $rows) {
    try {
        $evaluation = Invoke-RestMethod -Method Post -Uri "$($BaseUrl.TrimEnd('/'))/api/queries/$($row.queryId)/evaluations" -TimeoutSec 960
        $evaluation | ConvertTo-Json -Depth 100 -Compress | Add-Content -LiteralPath $jsonPath -Encoding utf8
        $summary = [pscustomobject]@{
            queryId=$row.queryId; questionId=$row.questionId; corpusId=$row.corpusId
            strategy=$row.strategy; split=$row.split; evaluationId=$evaluation.id
            status=$evaluation.status; score=$evaluation.score
            totalClaims=$evaluation.snapshot.totalClaims; supportedClaims=$evaluation.snapshot.supportedClaims
            model=$evaluation.snapshot.requestedModel; digest=$evaluation.snapshot.modelMetadata.digest
            evaluationMs=$evaluation.snapshot.evaluationMs; error=$evaluation.error
        }
    } catch {
        # Timeout de transporte não prova falha do servidor: consultar GET antes de repetir.
        $summary = [pscustomobject]@{
            queryId=$row.queryId; questionId=$row.questionId; corpusId=$row.corpusId
            strategy=$row.strategy; split=$row.split; evaluationId=$null
            status='TRANSPORT_ERROR'; score=$null; totalClaims=$null; supportedClaims=$null
            model=$null; digest=$null; evaluationMs=$null; error=$_.Exception.Message
        }
    }
    $summary | Export-Csv -LiteralPath $csvPath -NoTypeInformation -Append -Encoding utf8
    Write-Host "$($row.queryId): $($summary.status) score=$($summary.score)"
}
Write-Host "Registros: $jsonPath"
Write-Host "Resumo: $csvPath"
