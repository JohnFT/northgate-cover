package com.northgate.insurance.platform.idempotency;

import com.northgate.insurance.identity.internal.application.commands.createuser.CreateUserCommandHandler;
import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.annotation.Isolation;

import com.northgate.insurance.policy.internal.application.commands.cancel.CancelPolicyCommandHandler;
import com.northgate.insurance.policy.internal.application.commands.endorse.EndorsePolicyCommandHandler;
import com.northgate.insurance.policy.internal.application.commands.issue.IssuePolicyCommandHandler;
import com.northgate.insurance.policy.internal.application.commands.withdraw.WithdrawCancellationCommandHandler;
import com.northgate.insurance.quotation.internal.application.commands.approvequote.ApproveQuoteCommandHandler;
import com.northgate.insurance.quotation.internal.application.commands.createquote.CreateQuoteCommandHandler;
import com.northgate.insurance.quotation.internal.application.commands.rejectquote.RejectQuoteCommandHandler;

/**
 * The idempotency executor starts the transaction with the isolation the
 * controller passes, and the command handler joins it (REQUIRED), silently
 * ignoring its own declared isolation. Each controller's isolation must
 * therefore equal the isolation its handlers declare (ADR 0002).
 */
class IdempotentCommandIsolationTest {

    private static final String QUOTE_CONTROLLER = "com.northgate.insurance.quotation.internal.adapter.in.web.controllers.QuoteCommandController";

    private static final String POLICY_ISSUANCE_CONTROLLER = "com.northgate.insurance.policy.internal.adapter.in.web.controllers.PolicyIssuanceController";

    private static final String POLICY_COMMAND_CONTROLLER = "com.northgate.insurance.policy.internal.adapter.in.web.controllers.PolicyCommandController";

    private static final String USER_CONTROLLER = "com.northgate.insurance.identity.internal.adapter.in.web.controllers.UserAdministrationController";

    private final AnnotationTransactionAttributeSource attributes = new AnnotationTransactionAttributeSource(false);

    @Test
    void quoteControllerUsesQuoteHandlerIsolation() throws Exception {

        var isolation = controllerIsolation(QUOTE_CONTROLLER);

        assertThat(isolation).isEqualTo(handlerIsolation(CreateQuoteCommandHandler.class));
        assertThat(isolation).isEqualTo(handlerIsolation(ApproveQuoteCommandHandler.class));
        assertThat(isolation).isEqualTo(handlerIsolation(RejectQuoteCommandHandler.class));
    }

    @Test
    void policyIssuanceControllerUsesIssueHandlerIsolation() throws Exception {

        assertThat(controllerIsolation(POLICY_ISSUANCE_CONTROLLER))
                .isEqualTo(handlerIsolation(IssuePolicyCommandHandler.class))
                .isEqualTo(Isolation.REPEATABLE_READ.value());
    }

    @Test
    void policyCommandControllerUsesPolicyHandlerIsolation() throws Exception {

        var isolation = controllerIsolation(POLICY_COMMAND_CONTROLLER);

        assertThat(isolation)
                .isEqualTo(handlerIsolation(EndorsePolicyCommandHandler.class))
                .isEqualTo(handlerIsolation(CancelPolicyCommandHandler.class))
                .isEqualTo(handlerIsolation(WithdrawCancellationCommandHandler.class))
                .isEqualTo(Isolation.REPEATABLE_READ.value());
    }

    @Test
    void userControllerUsesCreateUserHandlerIsolation() throws Exception {

        assertThat(controllerIsolation(USER_CONTROLLER))
                .isEqualTo(handlerIsolation(CreateUserCommandHandler.class))
                .isEqualTo(Isolation.READ_COMMITTED.value());
    }

    private int handlerIsolation(Class<?> handlerType) {

        Method handle = Arrays.stream(handlerType.getDeclaredMethods())
                .filter(method -> method.getName().equals("handle"))
                .findFirst()
                .orElseThrow();

        var attribute = attributes.getTransactionAttribute(handle, handlerType);

        assertThat(attribute)
                .as("%s.handle must be transactional", handlerType.getSimpleName())
                .isNotNull();

        return attribute.getIsolationLevel();
    }

    private static int controllerIsolation(String controllerType) throws Exception {

        var field = Class.forName(controllerType).getDeclaredField("COMMAND_ISOLATION");

        field.setAccessible(true);

        return ((Isolation) field.get(null)).value();
    }
}
