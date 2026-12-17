@org.springframework.modulith.ApplicationModule(displayName = "Policy Management", allowedDependencies = { "shared",
                "shared::interfaces",
                "shared::audit",
                "shared::messaging",
                "shared::events",
                "shared::exceptions",
                "rating::api",
                "quotation::api",
                "user::api",
                "identity::api",
                "ledger::api" })
package com.northgate.insurance.policy;
