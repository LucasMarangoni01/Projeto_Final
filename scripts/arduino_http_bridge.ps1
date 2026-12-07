# FlangeGuard: ponte USB -> HTTP local. Windows PowerShell 5.1+.
# Usar somente se permitido pela politica do computador. Nao altera essa politica.
param(
    [Parameter(Mandatory=$true)][string]$Porta,
    [string]$Sensor = "SENSOR-0001",
    [ValidateRange(1,65535)][int]$HttpPort = 80,
    [int]$Baud = 9600
)
$ErrorActionPreference = "Stop"
if ($Sensor -cnotmatch '^[A-Za-z0-9_-]{1,60}$') { throw "Codigo de sensor invalido." }
$token = $env:FG_SENSOR_TOKEN
if (-not $token) {
    $secure = Read-Host "Token do sensor" -AsSecureString
    $ptr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try { $token = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($ptr) }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($ptr); $secure.Dispose() }
}
if (-not $token -or $token.Length -gt 128) { throw "Token invalido." }
Add-Type -AssemblyName System.Net.Http
$handler = [System.Net.Http.HttpClientHandler]::new()
$handler.UseProxy = $false
$handler.AllowAutoRedirect = $false
$client = [System.Net.Http.HttpClient]::new($handler)
$client.Timeout = [TimeSpan]::FromSeconds(2)
$device = $null
$url = "http://127.0.0.1:${HttpPort}/api/telemetria/leituras?codigo=$Sensor"
$pending = ""
$discard = $true
try {
    Write-Host "Destino: $url"
    Write-Host "Aguardando leituras numericas. Ctrl+C para sair."
    while ($true) {
        if ($null -eq $device -or -not $device.IsOpen) {
            if ($null -ne $device) { $device.Dispose() }
            $device = [System.IO.Ports.SerialPort]::new($Porta, $Baud, [System.IO.Ports.Parity]::None, 8, [System.IO.Ports.StopBits]::One)
            $device.DtrEnable = $true
            try { $device.Open(); $device.DiscardInBuffer() }
            catch {
                Write-Warning "Porta $Porta indisponivel. Feche o Monitor Serial e confirme a conexao; nova tentativa em 3 s."
                $device.Dispose(); $device = $null
                Start-Sleep -Seconds 3
                continue
            }
            $pending = ""; $discard = $true
            Write-Host "Arduino conectado em $Porta a $Baud baud."
        }
        try { $chunk = $device.ReadExisting() }
        catch {
            Write-Warning "Comunicacao serial interrompida. Aguardando retorno da mesma porta."
            $device.Dispose(); $device = $null
            $pending = ""; $discard = $true
            Start-Sleep -Seconds 3
            continue
        }
        if (-not $chunk) { Start-Sleep -Milliseconds 50; continue }
        $pending += $chunk
        $parts = $pending.Split([char]10)
        $pending = $parts[$parts.Length - 1]
        $value = $null
        for ($i = 0; $i -lt $parts.Length - 1; $i++) {
            if ($discard) { $discard = $false; continue }
            $line = $parts[$i]
            if ($line -cmatch '^[0-9]{1,4}\r?$') {
                $candidate = [int]$line.Trim()
                if ($candidate -le 1023) { $value = $candidate }
            }
        }
        if ($pending.Length -gt 128) { $pending = ""; $discard = $true }
        if ($null -eq $value) { continue }
        Write-Host "Arduino -> leitura bruta: $value"
        $json = @{
            token = $token
            idMensagem = [Guid]::NewGuid().ToString("N")
            valorBruto = $value
            coletadaEmEpochMs = [DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()
        } | ConvertTo-Json -Compress
        $body = [System.Net.Http.StringContent]::new($json, [Text.Encoding]::UTF8, "application/json")
        $ok = $false
        try {
            $response = $client.PostAsync($url, $body).GetAwaiter().GetResult()
            try {
                $status = [int]$response.StatusCode
                if ($status -eq 204) {
                    Write-Host "Leitura $value recebida pelo FlangeGuard."
                    $ok = $true
                 } else {
                    switch ($status) {
                        403 { Write-Warning "HTTP 403: rota HTTP desabilitada ou origem recusada. Confira app.telemetria.http.enabled=true e reinicie o Spring Boot." }
                        400 { Write-Warning "HTTP 400: amostra recusada. Confira token, sensor instalado e vinculo a flange ativa." }
                        404 { Write-Warning "HTTP 404: rota nao encontrada. Atualize o projeto e reinicie o Spring Boot." }
                        409 { Write-Warning "HTTP 409: mensagem duplicada." }
                        default { Write-Warning "HTTP ${status}: resposta inesperada." }
                    }
                }
            } finally { $response.Dispose() }
        } catch { Write-Warning "Servidor local indisponivel. Verifique o Spring Boot." }
        finally { $body.Dispose() }
        if (-not $ok) {
            try { $device.DiscardInBuffer() } catch { $device.Dispose(); $device = $null }
            $pending = ""
            $discard = $true
        }
    }
} finally {
    if ($null -ne $device) { $device.Dispose() }
    $client.Dispose()
    $token = $null
}
