# Authentication setup

The Google button starts Spring Security's Google OpenID Connect flow. Configure the backend environment before using it:

- `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET`: OAuth client credentials from Google Cloud Console.
- Add `http://localhost:8080/login/oauth2/code/google` as an authorized redirect URI in that OAuth client. For deployment, use the deployed backend URL with the same path.
- `FLEETOPS_FRONTEND_URL`: frontend origin, default `http://localhost:5173`.

Google sign-in matches the verified Google email to an existing active FleetOps user. Create or invite the user in FleetOps first; Google sign-in does not grant a role or create an account.

Password recovery sends a six-digit code by email. Configure SMTP on the backend with `SMTP_HOST`, `SMTP_PORT` (default `587`), `SMTP_USERNAME`, `SMTP_PASSWORD`, and `SMTP_FROM`.

The code expires after 10 minutes and is limited to five verification attempts. After verification, the reset session expires after 10 minutes and can be used once. Recovery codes and sessions are held in memory; restarting the backend invalidates outstanding codes.

The frontend can optionally set `VITE_GOOGLE_LOGIN_URL` to override the default Google authorization URL. `VITE_API_URL` should point to the backend API, default `http://localhost:8080/api`.
