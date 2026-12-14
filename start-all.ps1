# ==============================================================================
# TRAVEL MANAGEMENT PLATFORM - ONE-CLICK ALL-IN-ONE LAUNCHER
# ==============================================================================
# Leng duy nhat de khoi chay TOAN BO He Thong Backend Microservices & Frontend
# ==============================================================================

Write-Host "`n======================================================================" -ForegroundColor Cyan
Write-Host " KHOI CHAY TRON GOI: BACKEND MICROSERVICES + DOCKER INFRA + FRONTEND " -ForegroundColor Cyan
Write-Host "======================================================================" -ForegroundColor Cyan

$ROOT_DIR = $PSScriptRoot

# Load environment variables from .env
$envFile = Join-Path $ROOT_DIR ".env"
if (Test-Path $envFile) {
    Write-Host " Dang nap bien moi truong tu file .env..." -ForegroundColor Gray
    Get-Content $envFile | ForEach-Object {
        $line = $_.Trim()
        if ($line -and -not $line.StartsWith("#") -and $line.Contains("=")) {
            $parts = $line.Split("=", 2)
            $key = $parts[0].Trim()
            $value = $parts[1].Trim()
            [System.Environment]::SetEnvironmentVariable($key, $value, [System.EnvironmentVariableTarget]::Process)
        }
    }
}

# 1. Start Infrastructure Docker Containers (va dung cac app container Docker neu dang chiem cong 3000, 8080-8085)
Write-Host "`n[1/4] Dang khoi chay Ha Tang Docker (PostgreSQL pgvector, Redis, Kafka, Kafka UI, MinIO)..." -ForegroundColor Yellow
Set-Location -Path $ROOT_DIR
docker-compose stop api-gateway auth-service tour-service booking-service payment-service ai-service travel-frontend 2>$null
docker-compose up -d travel-postgres travel-redis travel-kafka travel-kafka-ui travel-minio

if ($LASTEXITCODE -ne 0) {
    Write-Host " Docker-compose gap loi. Vui long kiem tra Docker Desktop!" -ForegroundColor Red
    exit 1
}

$services = @(
    @{ Name = "API Gateway (Port 8080)";     Jar = "api-gateway\target\api-gateway-1.0.0-SNAPSHOT.jar" },
    @{ Name = "Auth Service (Port 8081)";    Jar = "auth-service\target\auth-service-1.0.0-SNAPSHOT.jar" },
    @{ Name = "Tour Service (Port 8082)";    Jar = "tour-service\target\tour-service-1.0.0-SNAPSHOT.jar" },
    @{ Name = "Booking Service (Port 8083)"; Jar = "booking-service\target\booking-service-1.0.0-SNAPSHOT.jar" },
    @{ Name = "Payment Service (Port 8084)"; Jar = "payment-service\target\payment-service-1.0.0-SNAPSHOT.jar" },
    @{ Name = "AI Service (Port 8085)";      Jar = "ai-service\target\ai-service-1.0.0-SNAPSHOT.jar" }
)

# 2. Build Java Microservices
Write-Host "`n[2/4] Kiem tra va dong goi cac Java Microservices..." -ForegroundColor Yellow
$missingJar = $false
foreach ($s in $services) {
    if (-not (Test-Path (Join-Path $ROOT_DIR $s.Jar))) {
        $missingJar = $true
        break
    }
}

$MVN_CMD = if (Get-Command "mvn" -ErrorAction SilentlyContinue) { "mvn" } elseif (Test-Path "$env:USERPROFILE\.m2\apache-maven-3.9.9\bin\mvn.cmd") { "$env:USERPROFILE\.m2\apache-maven-3.9.9\bin\mvn.cmd" } else { "mvn" }

function Stop-ProjectJavaServices {
    $procs = Get-CimInstance Win32_Process -Filter "Name='java.exe'" -ErrorAction SilentlyContinue |
        Where-Object { $_.CommandLine -match 'Travel_Management\\(api-gateway|auth-service|tour-service|booking-service|payment-service|ai-service)\\target' }
    foreach ($p in $procs) {
        Write-Host " -> Dung service cu PID $($p.ProcessId)..." -ForegroundColor Gray
        Stop-Process -Id $p.ProcessId -Force -ErrorAction SilentlyContinue
    }
}

if ($missingJar) {
    Write-Host " Dang bien dich Maven toan bo du an (clean install)..." -ForegroundColor Yellow
    Stop-ProjectJavaServices
    Start-Sleep -Seconds 2
    & $MVN_CMD clean install -DskipTests
    if ($LASTEXITCODE -ne 0) {
        Write-Host " Bien dich Maven gap loi. Vui long kiem tra code Java!" -ForegroundColor Red
        exit 1
    }
} else {
    Write-Host " Cac file JAR da co san! Bo qua buoc build de khoi dong ngay lap tuc." -ForegroundColor Green
    Stop-ProjectJavaServices
    Start-Sleep -Seconds 1
}

# 3. Launch 6 Java Microservices in background processes
Write-Host "`n[3/4] Dang khoi chay 6 Backend Microservices..." -ForegroundColor Yellow

foreach ($s in $services) {
    $jarPath = Join-Path $ROOT_DIR $s.Jar
    if (Test-Path $jarPath) {
        Write-Host " -> Dang khoi chay $($s.Name)..." -ForegroundColor Green
        Start-Process -FilePath "java" -ArgumentList "-Djava.net.preferIPv4Stack=true", "-Xms128m", "-Xmx384m", "-jar", $jarPath -WorkingDirectory $ROOT_DIR -WindowStyle Minimized
    } else {
        Write-Host " Khong tim thay file Jar: $($s.Jar)" -ForegroundColor Red
    }
}

# 4. Start Next.js Frontend
Write-Host "`n[4/4] Dang khoi chay Next.js Frontend Website (Port 3000)..." -ForegroundColor Yellow
$frontendDir = Join-Path $ROOT_DIR "travel-frontend"
Start-Process -FilePath "powershell" -ArgumentList "-NoExit", "-Command", "Set-Location '$frontendDir'; npm run dev"

Write-Host "`n======================================================================" -ForegroundColor Cyan
Write-Host " THANH CONG! TOAN BO HE THONG DA DUOC KHOI CHAY!" -ForegroundColor Cyan
Write-Host " Website Frontend:   http://localhost:3000" -ForegroundColor White
Write-Host " API Gateway:        http://localhost:8080" -ForegroundColor White
Write-Host " Kafka UI:           http://localhost:8088" -ForegroundColor White
Write-Host "======================================================================" -ForegroundColor Cyan
