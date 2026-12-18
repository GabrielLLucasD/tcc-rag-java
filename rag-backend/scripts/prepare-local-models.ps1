param([string]$Directory = (Join-Path $PSScriptRoot '../data/models'))
$ErrorActionPreference = 'Stop'
$modelRoot = [IO.Path]::GetFullPath($Directory)
New-Item -ItemType Directory -Path $modelRoot -Force | Out-Null
$artifacts = @(
    @{ Role='embedding'; Repo='BAAI/bge-m3'; Revision='5617a9f61b028005a4858fdac845db406aefb181'; Files=@('tokenizer.json') },
    @{ Role='generation'; Repo='Qwen/Qwen3-8B'; Revision='b968826d9c46dd6066d109eabc6255188de91218'; Files=@('tokenizer.json') },
    @{ Role='reranker'; Repo='onnx-community/bge-reranker-v2-m3-ONNX'; Revision='6f5ff65298512715a1e669753bc754d2bc8f367b'; Files=@('tokenizer.json','onnx/model.onnx','onnx/model.onnx_data') }
)
$manifest = [System.Collections.Generic.List[string]]::new()
foreach ($artifact in $artifacts) {
    $manifest.Add("$($artifact.Role).model=$($artifact.Repo)")
    $manifest.Add("$($artifact.Role).revision=$($artifact.Revision)")
    foreach ($file in $artifact.Files) {
        $relative = "$($artifact.Role)/$file"
        $destination = [IO.Path]::GetFullPath((Join-Path $modelRoot $relative))
        if (-not $destination.StartsWith($modelRoot + [IO.Path]::DirectorySeparatorChar, [StringComparison]::OrdinalIgnoreCase)) { throw 'Destino fora da pasta de modelos' }
        New-Item -ItemType Directory -Path (Split-Path $destination) -Force | Out-Null
        if (-not (Test-Path -LiteralPath $destination)) {
            Write-Output "Baixando $relative na revisão $($artifact.Revision)"
            $download = "$destination.part"
            Invoke-WebRequest -Uri "https://huggingface.co/$($artifact.Repo)/resolve/$($artifact.Revision)/$file" -OutFile $download
            Move-Item -LiteralPath $download -Destination $destination
        }
        $hash = (Get-FileHash -LiteralPath $destination -Algorithm SHA256).Hash.ToLowerInvariant()
        $manifest.Add("$relative.sha256=$hash")
    }
}
$manifest.Add('reranker.precision=float32')
$manifest.Add('reranker.base-model=BAAI/bge-reranker-v2-m3')
[IO.File]::WriteAllLines((Join-Path $modelRoot 'models.properties'), $manifest, [Text.Encoding]::ASCII)
Write-Output "Modelos preparados em $modelRoot. Não foi necessário Python."
