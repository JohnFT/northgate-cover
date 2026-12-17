@org.springframework.modulith.ApplicationModule(displayName = "Identity and Access Management", allowedDependencies = {
                "user::api",
                "user::security",
                "shared",
                "shared::interfaces",
                "shared::audit",
                "shared::messaging",
                "shared::events",
                "shared::exceptions",
                "platform::api" })
package com.northgate.insurance.identity;
