-- Mobile login: the app's own PKCE challenge rides along with the server-side WorkOS attempt.
create table if not exists mobile_auth_attempts
(
    state            text primary key,
    code_verifier    text   not null,
    client_challenge text   not null,
    expires_at       bigint not null
);

-- One-time handoff from the mobile callback to POST /auth/mobile/token. Only the code hash is stored.
create table if not exists mobile_auth_handoffs
(
    code_hash         text primary key,
    user_id           bigint not null references users (id) on delete cascade,
    workos_session_id text,
    client_challenge  text   not null,
    expires_at        bigint not null
);
