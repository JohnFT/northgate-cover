@org.springframework.modulith.ApplicationModule(displayName = "Identity and Access Management", allowedDependencies = {
                "user::api",
                "shared",
                "shared::interfaces",
                "shared::audit",
                "shared::messaging",
                "shared::events",
                "shared::exceptions" })
package com.northgate.insurance.identity;
