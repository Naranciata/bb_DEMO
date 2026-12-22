package com.bbdemo;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.concurrent.Executors;

public class ApiServer {

    public static void main(String[] args) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(8000), 0);
        server.createContext("/api/rooms", new RoomsHttpHandler());
        server.createContext("/api/bookings", new BookingsHttpHandler());
        server.createContext("/api/ota", new OperationsHttpHandler(true));
        server.createContext("/api/checkin", new OperationsHttpHandler(false));
        server.createContext("/api/ical", new IcalHttpHandler());
        server.createContext("/api/daily-rates", new DailyRatesHttpHandler());
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        System.out.println("Server started on port 8000");
    }
}
