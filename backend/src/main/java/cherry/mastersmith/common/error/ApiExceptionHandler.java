/*
 * Copyright 2026 agwlvssainokuni
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package cherry.mastersmith.common.error;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolationException;
import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.TypeMismatchException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpMediaTypeNotAcceptableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * API の処理の中で起きた失敗を1か所でエラー応答に変える（ERR-013）。
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class ApiExceptionHandler {

    private final ProblemResponder responder;

    public ApiExceptionHandler(ProblemResponder responder) {
        this.responder = responder;
    }

    @ExceptionHandler(ApiException.class)
    public void handleApi(ApiException e, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        int status = responder.catalog().get(e.code()).status();
        ErrorLogging.expected(e.code(), status, e);
        responder.write(request, response, e.code(), e.detail(), e.extensions());
    }

    @ExceptionHandler({
        BindException.class,
        HandlerMethodValidationException.class,
        ConstraintViolationException.class,
        TypeMismatchException.class,
        ServletRequestBindingException.class,
        MissingServletRequestPartException.class,
    })
    public void handleValidation(Exception e, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        respond(ProblemCodes.VALIDATION_FAILED, e, request, response);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public void handleNotReadable(
            HttpMessageNotReadableException e, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof RequestBodyTooLargeException tooLarge) {
                // ログは上限の確かめの所で出している
                responder.write(request, response, tooLarge.code(), null, Map.of());
                return;
            }
        }
        respond(ProblemCodes.MALFORMED_REQUEST, e, request, response);
    }

    @ExceptionHandler({NoHandlerFoundException.class, NoResourceFoundException.class})
    public void handleNotFound(Exception e, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        respond(ProblemCodes.NOT_FOUND, e, request, response);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public void handleMethod(
            HttpRequestMethodNotSupportedException e, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        Set<HttpMethod> supported = e.getSupportedHttpMethods();
        if (supported != null && !supported.isEmpty()) {
            response.setHeader(
                    HttpHeaders.ALLOW,
                    supported.stream().map(HttpMethod::name).sorted().collect(Collectors.joining(", ")));
        }
        respond(ProblemCodes.METHOD_NOT_ALLOWED, e, request, response);
    }

    @ExceptionHandler(HttpMediaTypeNotAcceptableException.class)
    public void handleNotAcceptable(Exception e, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        respond(ProblemCodes.NOT_ACCEPTABLE, e, request, response);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public void handleUnsupported(Exception e, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        respond(ProblemCodes.UNSUPPORTED_MEDIA_TYPE, e, request, response);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public void handleUploadSize(Exception e, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        respond(ProblemCodes.PAYLOAD_TOO_LARGE, e, request, response);
    }

    @ExceptionHandler(Exception.class)
    public void handleOther(Exception e, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        for (Throwable t = e; t != null; t = t.getCause()) {
            if (t instanceof RequestBodyTooLargeException tooLarge) {
                // ログは上限の確かめの所で出している
                responder.write(request, response, tooLarge.code(), null, Map.of());
                return;
            }
        }
        ErrorLogging.unexpected(ProblemCodes.INTERNAL_ERROR, 500, e);
        responder.write(request, response, ProblemCodes.INTERNAL_ERROR, null, Map.of());
    }

    private void respond(String code, Exception e, HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        int status = responder.catalog().get(code).status();
        if (status >= 500) {
            ErrorLogging.unexpected(code, status, e);
        } else {
            ErrorLogging.expected(code, status, e);
        }
        responder.write(request, response, code, null, Map.of());
    }
}
