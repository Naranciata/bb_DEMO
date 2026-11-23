package com.bbdemo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.lang.reflect.Proxy;
import java.net.SocketException;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.SQLNonTransientConnectionException;
import java.sql.Statement;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

class DatabaseResilienceTest {
    @Test
    void retriesReadOnceWithFreshConnectionAfterBrokenSocket() throws Exception {
        AtomicInteger supplierCalls = new AtomicInteger();
        Connection broken = connection((proxy, method, args) -> {
            if (method.getName().equals("createStatement")) throw new SQLNonTransientConnectionException("Socket error");
            return defaultValue(method.getReturnType());
        });
        Connection healthy = emptyRoomsConnection();
        BookingRepository repository = new BookingRepository(broken, () -> {
            supplierCalls.incrementAndGet();
            return healthy;
        });

        assertEquals(0, repository.findAllRooms().size());
        assertEquals(1, supplierCalls.get());
    }

    @Test
    void retriesOnlyOnceThenPropagatesConnectionFailure() {
        AtomicInteger supplierCalls = new AtomicInteger();
        Connection broken = brokenReadConnection();
        BookingRepository repository = new BookingRepository(broken, () -> {
            supplierCalls.incrementAndGet();
            return brokenReadConnection();
        });

        assertThrows(SQLNonTransientConnectionException.class, repository::findAllRooms);
        assertEquals(1, supplierCalls.get());
    }

    @Test
    void recognizesSocketCausesButDoesNotRetryOrdinarySqlErrors() {
        SQLException socketError = new SQLException("Pipe interrotta", new SocketException("Broken pipe"));
        assertFalse(DatabaseConfig.isConnectionFailure(new SQLException("Constraint violation", "23000")));
        org.junit.jupiter.api.Assertions.assertTrue(DatabaseConfig.isConnectionFailure(socketError));
    }

    private static Connection brokenReadConnection() {
        return connection((proxy, method, args) -> {
            if (method.getName().equals("createStatement")) throw new SQLNonTransientConnectionException("Socket error");
            return defaultValue(method.getReturnType());
        });
    }

    private static Connection emptyRoomsConnection() {
        ResultSet resultSet = (ResultSet) Proxy.newProxyInstance(ResultSet.class.getClassLoader(), new Class<?>[]{ResultSet.class},
            (proxy, method, args) -> method.getName().equals("next") ? false : defaultValue(method.getReturnType()));
        Statement statement = (Statement) Proxy.newProxyInstance(Statement.class.getClassLoader(), new Class<?>[]{Statement.class},
            (proxy, method, args) -> method.getName().equals("executeQuery") ? resultSet : defaultValue(method.getReturnType()));
        return connection((proxy, method, args) -> method.getName().equals("createStatement") ? statement : defaultValue(method.getReturnType()));
    }

    private static Connection connection(java.lang.reflect.InvocationHandler handler) {
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(), new Class<?>[]{Connection.class},
            (proxy, method, args) -> {
                if (method.getName().equals("isClosed")) return false;
                if (method.getName().equals("isValid")) return true;
                return handler.invoke(proxy, method, args);
            });
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive() || type == void.class) return null;
        if (type == boolean.class) return false;
        if (type == char.class) return '\0';
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0f;
        return 0d;
    }
}
