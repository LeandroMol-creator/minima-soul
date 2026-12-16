$ErrorActionPreference = 'Stop'
$base = 'https://minima-soul-media.minimasoul-music.workers.dev/'
$folder = Join-Path $env:USERPROFILE 'MinimaSoul-Midia-DEV-20261216-104445'
$names = @(
'rain.mp3',
'eb86b6d2-d66a-42fd-b3cb-d94e41420195.png',
'db5126a0-dcfb-4239-9ab3-092623bc66d4.webp',
'0a0d4258-8cd3-4c88-b9b0-9ccdc8b921f1.webp',
'7d7feea5-ee35-4314-938c-5cc4bfc722a2.mp3',
'86cc4bd3-cb88-499a-b5ef-99910c5b4e27.png',
'928b994b-7cf5-4d24-9024-f00c5f1bc7f7.webp',
'43bb7927-af84-4c0e-a29a-dbea06c257b4.webp',
'091ae400-fc6a-474c-bc84-e1b590ec325d.mp3',
'd43df5ff-b4af-4687-8b48-6e89bbfb9a45.png',
'a248f7bf-e048-4323-8131-2e2352a58dcb.webp',
'f9792f11-55be-4235-8bd9-369e0ad21633.webp',
'06fdb69c-ed1e-47ec-b02c-c6af03b920de.mp3',
'3cb2e4fe-85b6-466a-b676-f0da5be80382.png',
'cb76ef7b-380c-4f5c-9732-d89702b4dd13.webp',
'635efe7f-fc56-41e7-a28b-c80d7f5a9695.webp',
'd19cff1e-fc8e-484d-9a7a-84788c58c938.mp3',
'50edc319-cabc-4bab-b84a-78ab990df30b.png',
'c0b87a2e-baf8-4a6b-8530-ee9dc3195485.webp',
'59011898-5cbb-450f-beeb-22f17b16ca0c.webp',
'91b916c9-0181-44ec-a8e5-2990f7c82ee3.mp3',
'80ac8d2c-0552-4195-96be-f4488414b8ae.png',
'1f418963-a571-4bef-b239-614962f3af18.webp',
'be56abff-b055-4459-aaea-6f70019d2d00.webp',
'926a38f1-19a0-4615-87c3-4f99fd301d4a.mp3',
'31bc76d0-515f-4771-9fd9-48aa9dc63484.png',
'd4a0b1e4-fd09-4f9c-bbb6-99529cd5bd42.webp',
'9551b7ff-eb5f-41c9-a186-e434ff1b9894.webp',
'e5183624-8aa6-41e5-b553-586af28f6bbd.mp3',
'cf5b54ff-9e81-456c-80b8-1551ca2e0724.png',
'a0d56ca3-acb5-4878-aa95-1d0edfa46286.webp',
'1c6af625-5aab-4f8f-b60c-cd5c854d2be4.webp',
'41333483-87a3-46d2-b0ca-39b3803242f3.mp3',
'21dbe591-e74d-4a24-85b6-a9c2c6596313.png',
'9a9e6fdd-c6f0-4a2d-a96c-b8bcc6ebc341.webp',
'f7b9709f-d0c2-415a-bad7-3574eba25497.webp',
'8b89bdc8-63d4-4e2e-b937-fcd033a509a4.mp3',
'c2d64e8e-f3a7-48b9-ae9d-e3658a3cf108.png',
'81a783fd-25a8-4e8d-be5a-461f56004496.webp',
'7e641d94-6eca-4270-99fb-3d6397c9149f.webp',
'8fb2b6cd-dc72-431f-aa61-4d163a28fc4b.mp3',
'a35d031c-5c5b-4cd4-b76c-860f84d08def.png',
'726ae574-6fe3-4fb2-9a60-a143a0a12afe.webp',
'f705dd86-462d-47e6-bd45-e925f9345aa5.webp',
'060742ba-4773-4bda-b6e7-947fc5683227.mp3',
'64d7b69d-91e2-4a8d-b454-d5eff9c13450.png',
'44f3e0cf-697d-4263-ad81-a5574869a711.webp',
'60c3640c-dd90-427a-8778-3217a9417f03.webp'
)
$issues = @()
foreach ($name in $names) {
    try {
        $file = Get-Item -LiteralPath (Join-Path $folder $name)
        $response = Invoke-WebRequest -UseBasicParsing -Uri ($base+$name) -Method Head -TimeoutSec 20
        if ($response.StatusCode -ne 200 -or [long]$response.Headers['Content-Length'] -ne $file.Length) { throw 'Tamanho ou status incorreto' }
        if ($name.EndsWith('.mp3')) {
            $headers = & curl.exe --silent --show-error --max-time 20 --range 0-1023 --dump-header - --output NUL ($base+$name)
            if ($LASTEXITCODE -ne 0 -or !($headers -match '^HTTP/\S+ 206') -or !($headers -match ('^content-range: bytes 0-1023/'+$file.Length+'\s*$'))) {throw 'Streaming parcial indisponivel'}
        }
        Write-Host "OK $name" -ForegroundColor Green
    } catch {
        $issues += $name
        Write-Host "$name - $($_.Exception.Message)" -ForegroundColor Red
    }
    Start-Sleep -Milliseconds 250
}
Write-Host "Total: $($names.Count) | Problemas: $($issues.Count)"
if($issues.Count -gt 0){throw 'Nao publique a atualizacao antes de resolver os erros.'}
