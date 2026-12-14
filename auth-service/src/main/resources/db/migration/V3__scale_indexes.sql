-- Scale optimization indexes for auth-service (admin search & role joins)
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX IF NOT EXISTS idx_users_email_trgm
    ON users USING gin (LOWER(email) gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_user_profiles_fullname_trgm
    ON user_profiles USING gin (LOWER(full_name) gin_trgm_ops);

CREATE INDEX IF NOT EXISTS idx_user_roles_role_user
    ON user_roles (role_id, user_id);
