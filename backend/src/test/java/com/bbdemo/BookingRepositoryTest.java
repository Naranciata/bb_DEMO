package com.bbdemo;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.lang.reflect.Proxy;
import java.sql.PreparedStatement;
import java.sql.Types;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class BookingRepositoryTest {
    @Test
    void unassignedRoomIsBoundAsSqlNullAndAssignedRoomAsInteger() throws Exception {
        AtomicReference<Object[]> call = new AtomicReference<>();
        PreparedStatement statement = (PreparedStatement) Proxy.newProxyInstance(
            PreparedStatement.class.getClassLoader(), new Class<?>[]{PreparedStatement.class},
            (proxy, method, args) -> {
                if (method.getName().equals("setNull") || method.getName().equals("setInt")) call.set(args);
                return null;
            });

        BookingRepository.bindRoomId(statement, 1, 0);
        assertEquals(1, call.get()[0]);
        assertEquals(Types.INTEGER, call.get()[1]);

        BookingRepository.bindRoomId(statement, 1, 12);
        assertEquals(1, call.get()[0]);
        assertEquals(12, call.get()[1]);
    }
}
