CREATE TABLE IF NOT EXISTS owner_account (
    id         VARCHAR(20)  PRIMARY KEY,
    username   VARCHAR(100) NOT NULL,
    password   VARCHAR(100) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL
);
