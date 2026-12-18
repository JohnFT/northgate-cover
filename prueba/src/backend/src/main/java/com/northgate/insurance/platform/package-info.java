@org.springframework.modulith.ApplicationModule(displayName = "Platform Infrastructure", allowedDependencies = {
        "shared",
        "shared::interfaces",
        "shared::audit",
        "shared::messaging",
        "shared::events",
        "shared::exceptions"
})
package com.northgate.insurance.platform;
