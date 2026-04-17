# Nimons360 LiveKit Infrastructure 

This folder contains a deployable livekit server:

- LiveKit SFU server
- Token server (Node.js + Express)
- Caddy reverse proxy with automatic TLS

## Folder layout

- docker-compose.yml
- livekit.yaml
- Caddyfile
- .env.example
- token-server/

## Step-by-step to host (android requires secure connection for webrtc)

1. Prepare a VPS (or a computer).
2. Create two DNS A records to your VPS IP:
   - livekit.yourdomain.com
   - tokens.yourdomain.com
3. Install Docker on VPS:

```bash
curl -fsSL https://get.docker.com | sh
sudo systemctl enable --now docker
```

4. Copy this folder to VPS, for example:

```bash
sudo mkdir -p /opt/nimons360-livekit
sudo chown -R $USER:$USER /opt/nimons360-livekit
# copy files here (git clone or rsync or scp)
```

5. Generate LiveKit API key/secret:

```bash
docker run --rm livekit/livekit-server generate-keys
```

6. Create runtime env files:

```bash
cp .env.example .env
cp token-server/.env.example token-server/.env
```

7. Edit values:
   - In .env: set LIVEKIT_DOMAIN and TOKENS_DOMAIN
   - In livekit.yaml: replace API_KEY_PLACEHOLDER and API_SECRET_PLACEHOLDER
   - In token-server/.env: set LIVEKIT_API_KEY, LIVEKIT_API_SECRET, LIVEKIT_URL, NIMONS_API_BASE

8. Open firewall (UFW):

```bash
sudo ufw allow 22/tcp
sudo ufw allow 80/tcp
sudo ufw allow 443/tcp
sudo ufw allow 7881/tcp
sudo ufw allow 7882/udp
sudo ufw --force enable
```

9. Build and run:

```bash
docker compose up -d --build
```

10. Validate Phase L0:

```bash
curl -I https://livekit.yourdomain.com
curl https://tokens.yourdomain.com/health
```

Expected:
- livekit endpoint responds over HTTPS
- token health endpoint returns {"ok":true}

## Notes
- This setup intentionally keeps token-server bound on localhost only and exposed through Caddy.
