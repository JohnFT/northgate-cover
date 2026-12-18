package com.northgate.simple.marshaller;

import java.io.IOException;
import java.time.Clock;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import com.northgate.simple.bean.response.ErrorResponse;

import jakarta.servlet.http.HttpServletResponse;

/** Builds the single error body, and writes it where there is no controller (security filters). */
@Component
public class ErrorMarshaller {

    private final JsonMarshaller json;
    private final Clock clock;

    public ErrorMarshaller(JsonMarshaller json, Clock clock) {
        this.json = json;
        this.clock = clock;
    }

    public ErrorResponse error(int status, String code, String message, Map<String, Object> details,
            List<ErrorResponse.FieldError> errors) {
        return new ErrorResponse(status, code, message, details == null ? Map.of() : details,
                errors == null ? List.of() : errors, clock.instant());
    }

    public void write(HttpServletResponse response, int status, String code, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write(json.write(error(status, code, message, null, null)));
    }
}
