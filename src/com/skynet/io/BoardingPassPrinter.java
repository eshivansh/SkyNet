package com.skynet.io;

import com.skynet.enums.LoyaltyTier;
import com.skynet.enums.TicketStatus;
import com.skynet.model.SeatLayout;
import com.skynet.model.Ticket;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Writes a boarding pass to data/boarding-passes/<ticket>.txt and reads it back. */
public final class BoardingPassPrinter {
    public static final String FOLDER = "data/boarding-passes";
    private static final String LINE = "==========================================";

    private BoardingPassPrinter() {
    }

    /** The file that holds one ticket's boarding pass. */
    public static File fileFor(String ticketId) {
        return new File(FOLDER, ticketId.trim().toUpperCase() + ".txt");
    }

    /** Only confirmed tickets get a pass. Returns the file that was written. */
    public static File write(Ticket ticket) throws IOException {
        if (ticket.getStatus() != TicketStatus.CONFIRMED) {
            throw new IllegalStateException(ticket.getTicketId() + " is " + ticket.getStatus()
                    + ". Only confirmed tickets get a boarding pass.");
        }
        // creates the folder the first time
        new File(FOLDER).mkdirs();
        File file = fileFor(ticket.getTicketId());
        String issued = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"));
        // try-with-resources closes the file even if writing fails
        try (FileWriter writer = new FileWriter(file, StandardCharsets.UTF_8)) {
            writeLine(writer, LINE);
            writeLine(writer, "             SKYNET AIRLINES");
            writeLine(writer, "              BOARDING PASS");
            writeLine(writer, LINE);
            writeLine(writer, " Passenger : " + ticket.getPassenger().getName() + " (" + ticket.getPassenger().getTier() + ")");
            writeLine(writer, " Ticket    : " + ticket.getTicketId());
            writeLine(writer, " Flight    : " + ticket.getFlight().getFlightId() + "  "
                    + ticket.getFlight().getSource() + " -> " + ticket.getFlight().getDestination());
            writeLine(writer, " Seat      : " + ticket.getSeat() + " (" + SeatLayout.typeOf(ticket.getSeat()) + ")");
            writeLine(writer, " Class     : " + ticket.getFareClass());
            writeLine(writer, " Group     : " + groupFor(ticket.getPassenger().getTier()));
            writeLine(writer, String.format(" Fare paid : Rs.%,.2f", ticket.getFare()));
            writeLine(writer, " Issued    : " + issued);
            writeLine(writer, LINE);
        }
        return file;
    }

    /** Reads the file back with a FileReader, 64 characters at a time. */
    public static String read(String ticketId) throws IOException {
        StringBuilder text = new StringBuilder();
        char[] buffer = new char[64];
        try (FileReader reader = new FileReader(fileFor(ticketId), StandardCharsets.UTF_8)) {
            int count;
            while ((count = reader.read(buffer)) != -1) {
                text.append(buffer, 0, count);
            }
        }
        return text.toString();
    }

    /** Boarding group: 1 for VIP and PLATINUM, 2 for GOLD, 3 for everyone else. */
    private static int groupFor(LoyaltyTier tier) {
        if (tier == LoyaltyTier.VIP || tier == LoyaltyTier.PLATINUM) {
            return 1;
        }
        if (tier == LoyaltyTier.GOLD) {
            return 2;
        }
        return 3;
    }

    private static void writeLine(FileWriter writer, String text) throws IOException {
        writer.write(text);
        writer.write(System.lineSeparator());
    }
}
