@org.springframework.modulith.ApplicationModule(displayName = "Platform Infrastructure", allowedDependencies = {
                "shared",
                "shared::interfaces",
                "shared::audit",
                "shared::messaging",
                "shared::events"
})
package com.northgate.insurance.platform;
