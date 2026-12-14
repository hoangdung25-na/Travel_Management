#!/usr/bin/env bash
# ==============================================================================
# ONE-TIME AZURE VM BOOTSTRAP SCRIPT (Ubuntu 24.04 LTS)
# ==============================================================================
# Chạy 1 lần duy nhất sau khi tạo Azure VM:
#   chmod +x setup-vm.sh && sudo ./setup-vm.sh
# ==============================================================================
set -euo pipefail

APP_DIR="/opt/travel"
BACKUP_DIR="/opt/backups"
TARGET_USER="${SUDO_USER:-$USER}"

echo "[1/5] Configuring 4GB Swap..."
if [ ! -f /swapfile ]; then
    fallocate -l 4G /swapfile
    chmod 600 /swapfile
    mkswap /swapfile
    swapon /swapfile
    grep -q '/swapfile' /etc/fstab || echo '/swapfile none swap sw 0 0' >> /etc/fstab
    echo "Swap 4GB created."
else
    echo "Swap already exists, skipping."
fi

echo "[2/5] Installing Docker & Docker Compose plugin..."
if ! command -v docker >/dev/null 2>&1; then
    curl -fsSL https://get.docker.com | sh
fi
usermod -aG docker "$TARGET_USER"

echo "[3/5] Installing Caddy (Reverse Proxy + Auto SSL)..."
if ! command -v caddy >/dev/null 2>&1; then
    apt-get update
    apt-get install -y debian-keyring debian-archive-keyring apt-transport-https curl
    curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/gpg.key' | gpg --dearmor -o /usr/share/keyrings/caddy-stable-archive-keyring.gpg
    curl -1sLf 'https://dl.cloudsmith.io/public/caddy/stable/debian.deb.txt' | tee /etc/apt/sources.list.d/caddy-stable.list
    apt-get update
    apt-get install -y caddy
fi

echo "[4/5] Configuring UFW Firewall (only 22, 80, 443)..."
ufw allow 22/tcp
ufw allow 80/tcp
ufw allow 443/tcp
ufw --force enable

echo "[5/5] Preparing directories ($APP_DIR, $BACKUP_DIR)..."
mkdir -p "$APP_DIR/scripts" "$BACKUP_DIR"
chown -R "$TARGET_USER:$TARGET_USER" "$APP_DIR" "$BACKUP_DIR"

echo "=================================================================="
echo "VM bootstrap complete!"
echo "Next steps:"
echo "  1. Logout & login lại để nhận quyền docker (không cần sudo)"
echo "  2. Login GHCR: echo <GHCR_PAT> | docker login ghcr.io -u <GH_USER> --password-stdin"
echo "  3. Tạo file $APP_DIR/.env (chmod 600 $APP_DIR/.env)"
echo "  4. Sửa /etc/caddy/Caddyfile theo tên miền thật và chạy: sudo systemctl reload caddy"
echo "=================================================================="
