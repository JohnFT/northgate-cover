@ApplicationModule(displayName = "Quotation Managmenet", allowedDependencies = {
                "shared",
                "shared::interfaces",
                "shared::audit",
                "shared::messaging",
                "shared::events",
                "shared::exceptions",
                "rating::api",
                "user::api",
                "identity::api" })
package com.northgate.insurance.quotation;

import org.springframework.modulith.ApplicationModule;