package cat.udl.eps.softarch.demo.config;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.data.repository.support.QueryMethodParameterConversionException;
import org.springframework.data.rest.webmvc.RepositoryRestExceptionHandler;
import org.springframework.data.rest.webmvc.support.ExceptionMessage;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Turns malformed query parameters of Spring Data REST search endpoints
 * (e.g. {@code pickupTime=not-a-date} on {@code /vehicles/search/findAvailable})
 * into 400 Bad Request instead of the default 500.
 */
@RestControllerAdvice(basePackageClasses = RepositoryRestExceptionHandler.class)
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SearchParameterExceptionHandler {

    @ExceptionHandler(QueryMethodParameterConversionException.class)
    public ResponseEntity<ExceptionMessage> handleConversionFailure(QueryMethodParameterConversionException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(new ExceptionMessage(e));
    }
}
