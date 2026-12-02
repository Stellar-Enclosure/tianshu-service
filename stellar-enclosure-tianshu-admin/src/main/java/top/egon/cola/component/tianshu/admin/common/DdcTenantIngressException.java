package top.egon.cola.component.tianshu.admin.common;

/** Controlled tenant ingress failure containing only a protocol-safe status and code. */
public final class DdcTenantIngressException extends RuntimeException {
    private final int status;

    public DdcTenantIngressException(int status, String code) {
        super(requireCode(code));
        if (status != 400 && status != 409 && status != 503) {
            throw new IllegalArgumentException("Unsupported tenant ingress error status");
        }
        this.status = status;
    }

    public int status() {
        return status;
    }

    public String code() {
        return getMessage();
    }

    private static String requireCode(String code) {
        if (code == null || !code.matches("[A-Z][A-Z0-9_]{1,95}")) {
            throw new IllegalArgumentException("Invalid tenant ingress error code");
        }
        return code;
    }
}
