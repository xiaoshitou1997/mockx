package io.mockx.common.error;

public final class Asserts {

    private Asserts() {
    }

    public static void isTrue(boolean condition, ErrorCode errorCode, Object... args) {
        if (!condition) {
            throw new ServiceException(errorCode, args);
        }
    }

    public static <T> T notNull(T obj, ErrorCode errorCode, Object... args) {
        if (obj == null) {
            throw new ServiceException(errorCode, args);
        }
        return obj;
    }

    public static <T> java.util.Collection<T> notEmpty(java.util.Collection<T> collection, ErrorCode errorCode, Object... args) {
        if (collection == null || collection.isEmpty()) {
            throw new ServiceException(errorCode, args);
        }
        return collection;
    }
}
