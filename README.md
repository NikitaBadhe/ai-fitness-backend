# AI Fitness Microservices Platform

A scalable fitness tracking platform built using Spring Boot Microservices architecture.

## Features

- User Management
- Activity Tracking
- AI Fitness Recommendations
- Kafka Event Streaming
- MongoDB & PostgreSQL
- Eureka Service Discovery
- API Gateway
- JWT Authentication

## Tech Stack

- Java 21
- Spring Boot 3
- Spring Cloud
- Kafka
- MongoDB
- PostgreSQL
- Eureka Server
- OpenAI API

## Google sign-in

Authentication is handled by Keycloak. Configure Google as a Keycloak identity
provider in the `fitness-app` realm; the gateway continues to validate the
Keycloak-issued JWT, so Google credentials do not belong in this repository.

1. In Google Cloud Console, create an OAuth 2.0 **Web application** client and
   add this authorized redirect URI:
   `http://localhost:8181/realms/fitness-app/broker/google/endpoint`
2. In the Keycloak admin console (`http://localhost:8181/admin`), select the
   `fitness-app` realm and go to **Identity providers > Google**. Enter the
   Google client ID and client secret, then save. Keep the secret in Keycloak;
   do not put it in application configuration or source control.
3. Configure an OIDC client for your frontend in the same realm. Enable
   **Standard flow** and set its valid redirect URIs and web origins to your
   frontend's actual URLs. Do not use the `admin-cli` client for end-user
   sign-in.
4. Have the frontend start the OIDC authorization-code flow with PKCE against
   `http://localhost:8181/realms/fitness-app/protocol/openid-connect/auth`,
   using that frontend client ID, its registered redirect URI, and the
   `openid email profile` scopes. Keycloak's login page will offer Google.
   Exchange the returned authorization code at
   `http://localhost:8181/realms/fitness-app/protocol/openid-connect/token`
   and send the resulting access token to the API Gateway as
   `Authorization: Bearer <access-token>`.

The API Gateway validates tokens using the realm's Keycloak signing keys at
`http://localhost:8181/realms/fitness-app/protocol/openid-connect/certs`.
For production, use HTTPS and register the production callback and frontend
URLs with Google and Keycloak.
