package com.uxplima.auth.domain.hash;

public enum HashAlgorithm {
    ARGON2ID,
    BCRYPT,
    PBKDF2,
    AUTHME_SHA256,
    PBKDF2_HEX,
    ARGON2I,
    LEGACY_DIGEST,
    PBKDF2_DJANGO,
    SCRYPT
}
