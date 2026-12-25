package com.bank.smsconsumer;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import java.io.*;
import java.net.Socket;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@RestController
@RequestMapping("/api/atm-sim")
public class AtmSimulatorController {

    @GetMapping("/transact")
    public Map<String, Object> simulateAtmTransaction(
            @RequestParam(defaultValue = "withdrawal") String type,
            @RequestParam(defaultValue = "11638") String account,
            @RequestParam(defaultValue = "75.00") String amountUsd,
            @RequestParam(required = false) String origStan) {

        String stan = String.format("%06d", new Random().nextInt(999999));
        String rrn = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyMMddHHmmss"));
        String mti = "reversal".equalsIgnoreCase(type) ? "0420" : "0200";

        String procCode = "010000";
        if ("balance".equalsIgnoreCase(type)) procCode = "310000";
        else if ("deposit".equalsIgnoreCase(type)) procCode = "210000";
        else if ("ministatement".equalsIgnoreCase(type)) procCode = "380000";
        else if ("pos".equalsIgnoreCase(type)) procCode = "000000";

        long cents = Math.round(Double.parseDouble(amountUsd) * 100);
        Iso8583Message isoReq = new Iso8583Message(mti);
        isoReq.setField(2, "4532015112830366");
        isoReq.setField(3, procCode);
        isoReq.setField(4, String.format("%012d", cents));
        isoReq.setField(7, LocalDateTime.now().format(DateTimeFormatter.ofPattern("MMddHHmmss")));
        isoReq.setField(11, stan);
        isoReq.setField(37, rrn);
        isoReq.setField(41, "ATM-RUIRU-01");
        isoReq.setField(49, "840");
        if (origStan != null && !origStan.isEmpty()) isoReq.setField(90, origStan);
        isoReq.setField(102, account);

        String wireRequest = isoReq.pack();
        try (Socket socket = new Socket("localhost", 9583);
             PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
             BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()))) {

            out.println(wireRequest);
            String wireResponse = in.readLine();
            Iso8583Message isoResp = Iso8583Message.unpack(wireResponse);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("terminalId", "ATM-RUIRU-01");
            result.put("stan", stan);
            result.put("operation", type.toUpperCase());
            result.put("responseCodeDE39", isoResp.getField(39));
            result.put("status", "00".equals(isoResp.getField(39)) ? "APPROVED" : "DECLINED");
            result.put("authCodeDE38", isoResp.getField(38));
            result.put("atmReceiptDE120", isoResp.getField(120));
            result.put("balanceInfoDE54", isoResp.getField(54));
            result.put("isoRequestWire", wireRequest);
            result.put("isoResponseWire", wireResponse);
            return result;
        } catch (Exception e) {
            return Collections.singletonMap("error", e.getMessage());
        }
    }
}
