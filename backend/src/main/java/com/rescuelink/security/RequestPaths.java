package com.rescuelink.security;

import jakarta.servlet.http.HttpServletRequest;

/** Request path helpers shared by the security filters. */
final class RequestPaths {

    private RequestPaths() {
    }

    /**
     * The path inside the application, without the {@code /api} context path,
     * e.g. {@code /reports}. Taken from the request URI, which is set the same
     * way in a real server and in MockMvc (unlike the servlet path).
     */
    static String pathOf(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String context = request.getContextPath();
        String path = context != null && !context.isEmpty() && uri.startsWith(context)
                ? uri.substring(context.length())
                : uri;
        return path.isEmpty() ? "/" : path;
    }
}
