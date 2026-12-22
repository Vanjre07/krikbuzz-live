# Deployment

Use Docker Compose v2. Prepare .env from .env.example and choose unique random database and JWT secrets. JWT_SECRET must be at least 32 bytes. Provide ADMIN_EMAIL/ADMIN_PASSWORD only for initial administrative bootstrap.

```sh
docker compose config --quiet
docker compose up -d --build
docker compose ps
docker compose logs backend
```

For a managed production database, configure SPRING_DATASOURCE_URL and database credentials in your backend environment. The default Compose service uses the postgres hostname; Flyway runs during application startup. Redis must be reachable to support rate limiting. Configure FRONTEND_URL to the public HTTPS origin.

Use a public HTTPS reverse proxy or load balancer with upgrade headers, a long WebSocket idle timeout, persistent Java processes and health probes. Avoid sleeping instances. The application requires a durable PostgreSQL volume and tested backup restoration. Restrict the direct backend port and database/network services to the private network in production.

Set AI variables for actual provider usage. To enable background wicket push, configure VAPID_PUBLIC_KEY, VAPID_PRIVATE_KEY and VAPID_SUBJECT (a mailto: address or HTTPS URL). The service worker subscribes through browser PushManager. HTTPS or localhost is required.

Two backend instances can run with docker-compose.scale.yml alongside the base file. They share the same database, Redis and JWT key. See WEBSOCKET.md for delivery mechanics.

## Web Push setup

Generate a VAPID key pair once and retain it across restarts. With Node.js installed, run this locally to generate the expected base64url public and private keys:

```sh
node -e "const c=require('node:crypto').createECDH('prime256v1'); c.generateKeys(); const p=c.getPrivateKey(); console.log('VAPID_PUBLIC_KEY='+c.getPublicKey().toString('base64url')); console.log('VAPID_PRIVATE_KEY='+Buffer.concat([Buffer.alloc(32-p.length),p]).toString('base64url'))"
```

Copy the generated values into your ignored `.env`, set `VAPID_SUBJECT=mailto:you@example.com` using a real contact address, and recreate the backend with Compose. Sign in and select the notification bell in a browser that supports push. Grant permission. The service worker receives wicket messages and opens the match when a notification is selected. If background registration is unavailable, the open match can still show live wicket notifications.

## Public deployment on a persistent host

1. Provision or select a host capable of running Docker Compose v2 continuously, with DNS for the chosen application domain and persistent storage for PostgreSQL.
2. Clone the repository, copy `.env.example` to `.env`, set unique secrets, configure the optional AI/VAPID values and set `FRONTEND_URL=https://your-domain.example` to the actual origin.
3. Start the scale stack and check service health.

   ```sh
   docker compose -f docker-compose.yml -f docker-compose.scale.yml config --quiet
   docker compose -f docker-compose.yml -f docker-compose.scale.yml up -d --build --wait
   docker compose -f docker-compose.yml -f docker-compose.scale.yml ps
   ```

4. Configure an HTTPS reverse proxy for the domain that forwards the entire origin to the Compose Nginx service on port 3000. Preserve the host, forwarded protocol and WebSocket upgrade headers. Configure a sufficient idle timeout for persistent sockets. For a host-level Nginx server with TLS configured, the proxy location can use:

   ```nginx
   location / {
       proxy_pass http://127.0.0.1:3000;
       proxy_http_version 1.1;
       proxy_set_header Host $host;
       proxy_set_header X-Forwarded-Proto $scheme;
       proxy_set_header Upgrade $http_upgrade;
       proxy_set_header Connection $connection_upgrade;
       proxy_read_timeout 75s;
   }
   ```

   Define `map $http_upgrade $connection_upgrade { default upgrade; '' close; }` in the Nginx `http` context. Restrict public ingress to the TLS proxy and keep the database, Redis and backend ports private.

5. Verify `GET https://your-domain.example/api/health`, the match page, `wss://your-domain.example/ws?matchId=demo&since=0`, auth and the configured AI features. From `frontend`, set `BASE_URL` to the deployed origin and run the contract and load tests. Establish regular database backups and test restoring them before production use.

The measured results in [TESTING.md](TESTING.md) are from the local deployment. A public hosting environment has yet to be provisioned and tested.
