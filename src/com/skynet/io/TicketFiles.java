package com.skynet.io;

import com.skynet.db.BookingRecord;
import com.skynet.enums.LoyaltyTier;
import com.skynet.enums.TicketStatus;
import com.skynet.model.SeatLayout;
import com.skynet.model.Ticket;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.time.format.DateTimeFormatter;
import java.util.List;

// boarding pass: FileWriter/FileReader; bookings CSV: BufferedWriter/BufferedReader
public final class TicketFiles {
    public static final String FOLDER = "data";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd MMM yyyy HH:mm");
    private static final String LINE = "==========================================";

    private TicketFiles() {
    }

    public static File writeBoardingPass(Ticket ticket) throws IOException {
        if (ticket.getStatus() != TicketStatus.CONFIRMED) {
            throw new IllegalStateException(ticket.getTicketId() + " is " + ticket.getStatus()
                    + ". Only confirmed tickets get a boarding pass.");
        }
        new File(FOLDER).mkdirs();
        File file = new File(FOLDER, ticket.getTicketId() + ".txt");
        try (FileWriter writer = new FileWriter(file)) {
            writer.write(LINE + "\n");
            writer.write("        SKYNET AIRLINES - BOARDING PASS\n");
            writer.write(LINE + "\n");
            writer.write(" Passenger : " + ticket.getTraveller() + "\n");
            writer.write(" Booked by : " + ticket.getPassenger().getName() + " (" + ticket.getPassenger().getTier() + ")\n");
            writer.write(" Ticket    : " + ticket.getTicketId() + "\n");
            writer.write(" Flight    : " + ticket.getFlight().getFlightId() + "  " + ticket.getFlight().getRoute() + "\n");
            writer.write(" Departure : " + ticket.getFlight().getActualDeparture().format(TIME) + " IST\n");
            writer.write(" Seat      : " + ticket.getSeat() + " (" + SeatLayout.typeOf(ticket.getSeat()) + ")\n");
            writer.write(" Class     : " + ticket.getFareClass() + "\n");
            writer.write(" Group     : " + boardingGroup(ticket.getPassenger().getTier()) + "\n");
            writer.write(String.format(" Fare paid : Rs.%,.2f%n", ticket.getFare()));
            writer.write(LINE + "\n");
        }
        return file;
    }

    public static String read(File file) throws IOException {
        StringBuilder text = new StringBuilder();
        try (FileReader reader = new FileReader(file)) {
            int c;
            while ((c = reader.read()) != -1) {
                text.append((char) c);
            }
        }
        return text.toString();
    }

    public static File exportBookings(List<BookingRecord> records) throws IOException {
        new File(FOLDER).mkdirs();
        File file = new File(FOLDER, "bookings.csv");
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(file))) {
            writer.write("ticket,traveller,booked_by,tier,flight,route,class,fare,status,booked_at,seat");
            writer.newLine();
            for (BookingRecord r : records) {
                writer.write(String.join(",", r.getTicketId(), r.getPassengerName(), r.getBookedBy(), r.getTier(), r.getFlightId(),
                        r.getRoute(), r.getFareClass(), String.format("%.2f", r.getFare()), r.getStatus(),
                        r.getBookedAt().toString(), r.getSeat() == null ? "" : r.getSeat()));
                writer.newLine();
            }
        }
        return file;
    }

    // validates every row; returns {rows, confirmed rows, confirmed revenue}
    public static double[] readBookingsCsv(File file) throws IOException {
        double rows = 0;
        double confirmed = 0;
        double revenue = 0;
        try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
            reader.readLine();
            String line;
            while ((line = reader.readLine()) != null) {
                String[] cols = line.split(",", -1);
                if (cols.length != 11) {
                    throw new IOException("Bad CSV row: " + line);
                }
                rows++;
                if (cols[8].equals("CONFIRMED")) {
                    confirmed++;
                    revenue += Double.parseDouble(cols[7]);
                }
            }
        }
        return new double[] {rows, confirmed, revenue};
    }

    private static int boardingGroup(LoyaltyTier tier) {
        if (tier == LoyaltyTier.VIP || tier == LoyaltyTier.PLATINUM) {
            return 1;
        }
        return tier == LoyaltyTier.GOLD ? 2 : 3;
    }
}
