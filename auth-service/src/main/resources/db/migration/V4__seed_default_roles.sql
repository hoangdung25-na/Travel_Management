-- Ensure base system roles exist in all environments (including prod where AuthDataInitializer is disabled)
INSERT INTO roles (code, description)
VALUES
    ('ROLE_ADMIN', 'System Administrator'),
    ('ROLE_TOURIST', 'Standard Tourist'),
    ('ROLE_GUIDE', 'Tour Guide')
ON CONFLICT (code) DO NOTHING;
