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

No external hosting resources were purchased or provisioned.