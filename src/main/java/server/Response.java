package server;

/** A handler result with an explicit status (handlers returning a plain object mean 200). */
public final class Response {

    private final int status;
    private final Object body;

    public Response(int status, Object body) {
        this.status = status;
        this.body = body;
    }

    public static Response created(Object body) {
        return new Response(201, body);
    }

    public int getStatus() {
        return status;
    }

    public Object getBody() {
        return body;
    }
}
