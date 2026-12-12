package top.egon.cola.component.tianshu.admin.modeling;

import org.springframework.http.HttpStatus;

public class TianshuModelingException extends RuntimeException {

    private final HttpStatus status;

    public TianshuModelingException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public static TianshuModelingException badRequest(String msg) {
        return new TianshuModelingException(HttpStatus.BAD_REQUEST, msg);
    }

    public static TianshuModelingException unauthorized(String msg) {
        return new TianshuModelingException(HttpStatus.UNAUTHORIZED, msg);
    }

    public static TianshuModelingException forbidden(String msg) {
        return new TianshuModelingException(HttpStatus.FORBIDDEN, msg);
    }

    public static TianshuModelingException notFound(String msg) {
        return new TianshuModelingException(HttpStatus.NOT_FOUND, msg);
    }

    public static TianshuModelingException conflict(String msg) {
        return new TianshuModelingException(HttpStatus.CONFLICT, msg);
    }
}
