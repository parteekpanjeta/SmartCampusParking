package exception;

/** A business rule was violated (not found / conflict / invalid). The web layer maps the kind to an HTTP status. */
public class BusinessRuleException extends Exception {

    private static final long serialVersionUID = 1L;

    public enum Kind { NOT_FOUND, CONFLICT, INVALID }

    private final Kind kind;

    public BusinessRuleException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind getKind() {
        return kind;
    }
}
