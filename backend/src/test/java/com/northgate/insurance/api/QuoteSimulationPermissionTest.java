package com.northgate.insurance.api;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

import org.mockito.MockMakers;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.northgate.insurance.identity.api.interfaces.AuthorizationServiceInterface;
import com.northgate.insurance.identity.api.interfaces.CurrentActorProviderInterface;
import com.northgate.insurance.identity.api.models.Permission;
import com.northgate.insurance.identity.internal.application.exceptions.AuthorizationDeniedException;
import com.northgate.insurance.platform.internal.adapters.in.web.exceptions.GlobalExceptionHandler;
import com.northgate.insurance.quotation.internal.adapter.in.web.controllers.QuoteSimulationController;
import com.northgate.insurance.rating.api.interfaces.MarketConfigurationProviderInterface;
import com.northgate.insurance.rating.api.interfaces.RatingServiceInterface;
import com.northgate.insurance.user.api.models.UserId;

class QuoteSimulationPermissionTest {
    @Test
    void deniesSimulationWithoutQuoteCreate() throws Exception {
        // Every current role includes QUOTE_CREATE, so simulate a denied permission directly.
        var settings = withSettings().mockMaker(MockMakers.PROXY);
        var actors = mock(CurrentActorProviderInterface.class, settings);
        var actor = UserId.generate();
        when(actors.requireCurrentActor()).thenReturn(actor);
        var authorization = mock(AuthorizationServiceInterface.class, settings);
        doThrow(new AuthorizationDeniedException()).when(authorization)
                .requirePermission(actor, Permission.QUOTE_CREATE);
        var controller = new QuoteSimulationController(actors, authorization,
                mock(MarketConfigurationProviderInterface.class, settings), mock(RatingServiceInterface.class, settings));
        MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler(Clock.systemUTC()))
                .build().perform(post("/api/quotes/simulations")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"businessType":"OFFICE","insuredValues":[10000]}
                                """))
                .andExpect(status().isForbidden());
    }
}
