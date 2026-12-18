package com.northgate.simple.marshaller;

import java.io.IOException;

import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import com.northgate.simple.bean.response.ErrorResponse;

import jakarta.servlet.http.HttpServletResponse;

/**
 * ErrorResponse → JSON HTTP body, for the places with no controller to do it
 * (security filters). Building the ErrorResponse is ErrorMapper's job.
 */
@Component
public class ErrorMarshaller {

    private final JsonMarshaller json;

    public ErrorMarshaller(JsonMarshaller json) {
        this.json = json;
    }

    public void marshal(ErrorResponse error, HttpServletResponse response) throws IOException {
        response.setStatus(error.status());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(json.marshal(error));
    }
}
