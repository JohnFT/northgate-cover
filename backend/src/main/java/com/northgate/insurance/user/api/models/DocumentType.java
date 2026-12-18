package com.northgate.insurance.user.api.models;

/**
 * Kind of identification document. Stored by name: renaming a constant needs a
 * migration of {@code write_model.users.id_type}.
 */
public enum DocumentType {
    /** Cédula de ciudadanía. */
    CC,
    /** Cédula de extranjería. */
    CE,
    /** Tarjeta de identidad. */
    TI,
    PASSPORT
}
