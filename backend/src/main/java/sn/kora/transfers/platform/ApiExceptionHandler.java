package sn.kora.transfers.platform;

import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import sn.kora.transfers.shared.BusinessRuleException;

/** Traduit les refus métier en réponses RFC 9457 avec un code stable ({@code code}). */
@RestControllerAdvice
class ApiExceptionHandler {

  @ExceptionHandler(BusinessRuleException.class)
  ProblemDetail onBusinessRule(BusinessRuleException exception) {
    var status = switch (exception.kind()) {
      case NOT_FOUND -> HttpStatus.NOT_FOUND;
      case FORBIDDEN -> HttpStatus.FORBIDDEN;
      case CONFLICT -> HttpStatus.CONFLICT;
      case UNPROCESSABLE -> HttpStatus.UNPROCESSABLE_CONTENT;
    };
    var problem = ProblemDetail.forStatusAndDetail(status, exception.getMessage());
    problem.setProperty("code", exception.code());
    return problem;
  }

  @ExceptionHandler(IllegalArgumentException.class)
  ProblemDetail onInvalidValue(IllegalArgumentException exception) {
    var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
    problem.setProperty("code", "INVALID_FORMAT");
    return problem;
  }

  @ExceptionHandler(MissingRequestHeaderException.class)
  ProblemDetail onMissingHeader(MissingRequestHeaderException exception) {
    var problem = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, exception.getMessage());
    problem.setProperty("code", "MISSING_HEADER");
    return problem;
  }
}
