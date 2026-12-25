package com.bank.smsconsumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import javax.annotation.PostConstruct;
import javax.annotation.PreDestroy;
import java.io.*;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.net.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.concurrent.*;

@Component
public class Iso8583SwitchServer {
    private static final Logger log = LoggerFactory.getLogger(Iso8583SwitchServer.class);
    private static final String USER = "DENISHOSONGO", PASS = "123456", CO = "GB0010001", POOL = "13315";
    private final T24OfsClient ofsClient;
    private ServerSocket serverSocket;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final Map<String, String> stanMap = new ConcurrentHashMap<>();
    private volatile boolean running = true;

    public Iso8583SwitchServer(T24OfsClient ofsClient) { this.ofsClient = ofsClient; }

    @PostConstruct
    public void startSwitch() {
        executor.submit(() -> {
            try {
                serverSocket = new ServerSocket(9583);
                log.info("ISO 8583 FULL ATM/POS SWITCH LISTENING ON TCP PORT 9583");
                while (running) {
                    Socket client = serverSocket.accept();
                    executor.submit(() -> handleClient(client));
                }
            } catch (Exception e) { if (running) log.error("ISO Switch error", e); }
        });
    }

    @PreDestroy
    public void stopSwitch() {
        running = false;
        try { if (serverSocket != null) serverSocket.close(); } catch (Exception ignored) {}
        executor.shutdownNow();
    }

    private void handleClient(Socket client) {
        try (BufferedReader in = new BufferedReader(new InputStreamReader(client.getInputStream()));
             PrintWriter out = new PrintWriter(client.getOutputStream(), true)) {
            String line;
            while ((line = in.readLine()) != null) {
                log.info("[ISO-IN] <-- {}", line);
                String reply = process(Iso8583Message.unpack(line)).pack();
                log.info("[ISO-OUT] --> {}", reply);
                out.println(reply);
            }
        } catch (Exception e) { log.warn("ATM disconnected: {}", e.getMessage()); }
    }

    private Iso8583Message process(Iso8583Message req) {
        String mti = req.getMti(), pc = req.getField(3), acct = req.getField(102), stan = req.getField(11);
        String term = req.getField(41) != null ? req.getField(41) : "ATM-RUIRU-01";
        Iso8583Message resp = new Iso8583Message("0420".equals(mti) ? "0430" : "0210");
        for (int f : new int[]{2, 3, 4, 11, 37, 41, 102}) resp.setField(f, req.getField(f));
        resp.setField(49, req.getField(49) != null ? req.getField(49) : "840");

        if ("0420".equals(mti)) {
            String origStan = req.getField(90) != null ? req.getField(90) : stan;
            String ftRef = stanMap.get(origStan);
            if (ftRef == null) { resp.setField(39, "25"); resp.setField(120, "STAN NOT FOUND"); return resp; }
            String r = ofsClient.sendOfsRequest("FUNDS.TRANSFER,SSI.SMS/R/PROCESS," + USER + "/" + PASS + "," + ftRef);
            resp.setField(39, (r.contains("/1/") || r.contains("//1")) ? "00" : "05");
            resp.setField(38, "REV000");
            resp.setField(120, receipt(term, "ATM REVERSAL", ftRef, centsToUsd(req.getField(4)), getBal(acct)));
            return resp;
        }
        if ("310000".equals(pc)) {
            String bal = getBal(acct);
            resp.setField(38, "BAL999"); resp.setField(39, "N/A".equals(bal) ? "05" : "00");
            resp.setField(54, "1002840C" + usdToCents(bal));
            resp.setField(120, receipt(term, "BALANCE INQUIRY", "INQ-" + stan, "0.00", bal));
            return resp;
        }
        if ("380000".equals(pc)) {
            StringBuilder sb = new StringBuilder("MINI STMT ACCT ").append(acct);
            stanMap.forEach((k, v) -> sb.append(" | STAN ").append(k).append(":").append(v));
            sb.append(" | AVAIL BAL: USD ").append(getBal(acct));
            resp.setField(38, "STM999"); resp.setField(39, "00"); resp.setField(120, sb.toString());
            return resp;
        }
        if ("010000".equals(pc) || "000000".equals(pc) || "210000".equals(pc)) {
            boolean dep = "210000".equals(pc);
            String amt = centsToUsd(req.getField(4));
            String ofs = "FUNDS.TRANSFER,SSI.SMS/I/PROCESS," + USER + "/" + PASS + ",,TRANSACTION.TYPE::=AC,DEBIT.ACCT.NO::="
                       + (dep ? POOL : acct) + ",DEBIT.CURRENCY::=USD,DEBIT.AMOUNT::=" + amt + ",CREDIT.ACCT.NO::=" + (dep ? acct : POOL);
            String r = ofsClient.sendOfsRequest(ofs);
            if (r.contains("/1/") || r.contains("//1")) {
                String ftRef = r.split("/")[0];
                if (stan != null) stanMap.put(stan, ftRef);
                String bal = getBal(acct);
                resp.setField(38, ftRef.substring(Math.max(0, ftRef.length() - 6)));
                resp.setField(39, "00");
                resp.setField(54, "1002840C" + usdToCents(bal));
                resp.setField(120, receipt(term, dep ? "ATM CASH DEPOSIT" : "ATM CASH WITHDRAWAL", ftRef, amt, bal));
            } else {
                resp.setField(39, r.toUpperCase().contains("INSUFFICIENT") ? "51" : "05");
                resp.setField(120, "DECLINED: " + r);
            }
            return resp;
        }
        resp.setField(39, "12");
        return resp;
    }

    private String receipt(String term, String txn, String ref, String amt, String bal) {
        String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        return "STRAJ ATM RECEIPT | TERM:" + term + " | " + ts + " | " + txn + " | REF:" + ref + " | USD " + amt + " | BAL:USD " + bal + " | SMS SENT";
    }

    private String centsToUsd(String c) {
        return c == null ? "0.00" : new BigDecimal(c).divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP).toPlainString();
    }

    private String usdToCents(String u) {
        if ("N/A".equals(u)) return "000000000000";
        long c = new BigDecimal(u.replace(",", "")).multiply(new BigDecimal("100")).longValue();
        return String.format("%012d", Math.max(0, c));
    }

    private String getBal(String acct) {
        String r = ofsClient.sendOfsRequest("ENQUIRY.SELECT,," + USER + "/" + PASS + "/" + CO + ",ACCOUNT-LIST,@ID:EQ=" + acct);
        int q = r.indexOf('"');
        if (q != -1) {
            String[] cols = r.substring(q).split("\"\\s+\"");
            for (int i = 4; i < cols.length; i++) {
                String v = cols[i].replace("\"", "").trim();
                if (v.replace(",", "").matches("-?\\d+(\\.\\d+)?")) return v;
            }
        }
        return "N/A";
    }
}
