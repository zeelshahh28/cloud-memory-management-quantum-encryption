package com.zeelshah.cloudmemory.model;

/** The kinds of events written to the security log. */
public enum SecurityOperation {
    REGISTER,
    LOGIN,
    LOGOUT,
    ALLOCATE,
    FREE,
    STORE_DATA,
    READ_DATA,
    VERIFY_INTEGRITY,
    GRANT_ACCESS,
    REVOKE_ACCESS,
    SET_NODE_AVAILABILITY,
    ACCESS_DENIED
}
