package com.bank.smsconsumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.math.RoundingMode;

@RestController
@RequestMapping("/api/ussd")
public class UssdBankingController {

    private static final Logger log = LoggerFactory.getLogger(UssdBankingController.class);
    private final T24OfsClient ofsClient;

    private static final String T24_USER = "DENISHOSONGO";
    private static final String T24_PASS = "123456";
    private static final String CUSTOMER_ACCT = "11638";
    private static final String AIRTIME_POOL_ACCT = "13315";
    private static final String LOAN_POOL_ACCT = "13315";

    public UssdBankingController(T24OfsClient ofsClient) {
        this.ofsClient = ofsClient;
    }

    @PostMapping(value = "/callback", produces = MediaType.TEXT_PLAIN_VALUE)
    public String handleUssdCallback(
            @RequestParam(value = "sessionId", required = false) String sessionId,
            @RequestParam(value = "serviceCode", required = false) String serviceCode,
            @RequestParam(value = "phoneNumber", required = false) String phoneNumber,
            @RequestParam(value = "text", defaultValue = "") String text) {

        String[] inputs = text.isEmpty() ? new String[0] : text.split("\\*");

        if (inputs.length == 0) {
            return "CON Welcome to STRAJ T24 Mobile Banking\n"
                 + "1. Check Account Balance\n"
                 + "2. Buy Airtime\n"
                 + "3. Transfer Funds\n"
                 + "4. Mobile Loans\n"
                 + "5. My Account Details";
        }

        switch (inputs[0]) {
            case "1":
                return handleBalanceInquiry();
            case "2":
                return handleBuyAirtime(inputs, phoneNumber);
            case "3":
                return handleFundsTransfer(inputs);
            case "4":
                return handleLoansMenu(inputs);
            case "5":
                return handleAccountDetails(phoneNumber);
            default:
                return "END Invalid selection. Please dial again.";
        }
    }

    private String[] fetchAccountSnapshot() {
        String ofs = "ENQUIRY.SELECT,," + T24_USER + "/" + T24_PASS + ",ACCOUNT-LIST,@ID:EQ=" + CUSTOMER_ACCT;
        String reply = ofsClient.sendOfsRequest(ofs);
        log.info("RAW ENQUIRY REPLY: {}", reply);

        String title = "LINDSAY FOX";
        String branch = "GB-001-0001 (Model Bank)";
        String category = "1001 (Current Acct)";
        String currency = "USD";
        String balance = "N/A";

        int firstQuote = reply.indexOf('"');
        if (firstQuote != -1) {
            String dataRow = reply.substring(firstQuote);
            String[] cols = dataRow.split("\"\\s+\"");
            for (int i = 0; i < cols.length; i++) {
                cols[i] = cols[i].replace("\"", "").trim();
            }
            if (cols.length > 1 && !cols[1].isEmpty()) currency = cols[1];
            if (cols.length > 3 && !cols[3].isEmpty()) {
                String custId = (cols.length > 2 && !cols[2].isEmpty()) ? " (Cust ID: " + cols[2] + ")" : "";
                title = cols[3] + custId;
            }
            if (cols.length > 4 && !cols[4].isEmpty()) balance = cols[4];
            if (cols.length > 5 && !cols[5].isEmpty()) category = cols[5];
            if (cols.length > 6 && !cols[6].isEmpty()) branch = cols[6];
        }
        return new String[]{title, branch, category, currency, balance};
    }

    private String handleBalanceInquiry() {
        String[] snap = fetchAccountSnapshot();
        return "END Account: " + CUSTOMER_ACCT + " (" + snap[0] + ")\n"
             + "Branch: " + snap[1] + "\n"
             + "Available Balance: " + snap[3] + " " + snap[4];
    }

    private String handleAccountDetails(String phoneNumber) {
        String[] snap = fetchAccountSnapshot();
        return "END T24 Customer Profile:\n"
             + "Name: " + snap[0] + "\n"
             + "Branch: " + snap[1] + "\n"
             + "Account: " + CUSTOMER_ACCT + "\n"
             + "Category: " + snap[2] + "\n"
             + "Mobile: " + phoneNumber;
    }

    private String handleBuyAirtime(String[] inputs, String callerPhone) {
        if (inputs.length == 1) {
            return "CON Buy Airtime:\n"
                 + "1. My Number (" + callerPhone + ")\n"
                 + "2. Another Number";
        }
        if ("1".equals(inputs[1])) {
            if (inputs.length == 2) {
                return "CON Enter Airtime Amount (USD):";
            }
            if (inputs.length == 3) {
                String amount = inputs[2].trim();
                return executeOfsTransfer(CUSTOMER_ACCT, AIRTIME_POOL_ACCT, amount,
                        "Airtime Purchase (" + callerPhone + ")");
            }
        } else if ("2".equals(inputs[1])) {
            if (inputs.length == 2) {
                return "CON Enter Recipient Phone (e.g. 0790080461):";
            }
            if (inputs.length == 3) {
                return "CON Enter Airtime Amount (USD):";
            }
            if (inputs.length == 4) {
                String targetPhone = inputs[2].trim();
                String amount = inputs[3].trim();
                return executeOfsTransfer(CUSTOMER_ACCT, AIRTIME_POOL_ACCT, amount,
                        "Airtime Purchase (" + targetPhone + ")");
            }
        }
        return "END Invalid Airtime option.";
    }

    private String handleFundsTransfer(String[] inputs) {
        if (inputs.length == 1) {
            return "CON Enter Destination Account No (e.g. 13315):";
        }
        if (inputs.length == 2) {
            return "CON Enter Transfer Amount (USD):";
        }
        if (inputs.length == 3) {
            String destAcct = inputs[1].trim();
            String amount = inputs[2].trim();
            return "CON Confirm Transfer of USD " + amount + " to Acct " + destAcct + "?\n"
                 + "1. Confirm\n"
                 + "2. Cancel";
        }
        if (inputs.length == 4) {
            if ("1".equals(inputs[3])) {
                String destAcct = inputs[1].trim();
                String amount = inputs[2].trim();
                return executeOfsTransfer(CUSTOMER_ACCT, destAcct, amount, "Funds Transfer to " + destAcct);
            }
            return "END Transaction cancelled.";
        }
        return "END Invalid transfer input.";
    }

    private String handleLoansMenu(String[] inputs) {
        if (inputs.length == 1) {
            return "CON Mobile Loans:\n"
                 + "1. Check Loan Limit\n"
                 + "2. Apply for Instant Loan\n"
                 + "3. Repay Loan";
        }

        if ("1".equals(inputs[1])) {
            BigDecimal limit = calculateEligibleLoanLimit();
            return "END Your Qualified Instant Loan Limit is:\n"
                 + "USD " + limit.toPlainString() + "\n"
                 + "Interest: 5% flat (30 days)";
        }

        if ("2".equals(inputs[1])) {
            BigDecimal limit = calculateEligibleLoanLimit();
            if (inputs.length == 2) {
                return "CON Max Limit: USD " + limit.toPlainString() + "\n"
                     + "Enter Loan Amount to Borrow (USD):";
            }
            if (inputs.length == 3) {
                try {
                    BigDecimal reqAmt = new BigDecimal(inputs[2].trim());
                    if (reqAmt.compareTo(BigDecimal.ZERO) <= 0 || reqAmt.compareTo(limit) > 0) {
                        return "END Requested amount exceeds your USD " + limit.toPlainString() + " limit.";
                    }
                    return executeOfsTransfer(LOAN_POOL_ACCT, CUSTOMER_ACCT, reqAmt.toPlainString(),
                            "Instant Loan Disbursement");
                } catch (NumberFormatException e) {
                    return "END Invalid loan amount entered.";
                }
            }
        }

        if ("3".equals(inputs[1])) {
            if (inputs.length == 2) {
                return "CON Enter Loan Repayment Amount (USD):";
            }
            if (inputs.length == 3) {
                String repayAmt = inputs[2].trim();
                return executeOfsTransfer(CUSTOMER_ACCT, LOAN_POOL_ACCT, repayAmt, "Loan Repayment");
            }
        }

        return "END Invalid Loan option.";
    }

    private String executeOfsTransfer(String debitAcct, String creditAcct, String amount, String label) {
        String ofs = "FUNDS.TRANSFER,SSI.SMS/I/PROCESS," + T24_USER + "/" + T24_PASS + ",,"
                   + "TRANSACTION.TYPE::=AC,"
                   + "DEBIT.ACCT.NO::=" + debitAcct + ","
                   + "DEBIT.CURRENCY::=USD,"
                   + "DEBIT.AMOUNT::=" + amount + ","
                   + "CREDIT.ACCT.NO::=" + creditAcct;

        String reply = ofsClient.sendOfsRequest(ofs);
        if (reply.contains("/1/") || reply.contains("//1")) {
            String ftRef = reply.split("/")[0];
            return "END " + label + " Successful!\n"
                 + "T24 Ref: " + ftRef + "\n"
                 + "Amount: USD " + amount + "\n"
                 + "SMS alert sent.";
        }
        return "END " + label + " Failed:\n" + reply;
    }

    private BigDecimal calculateEligibleLoanLimit() {
        String[] snap = fetchAccountSnapshot();
        String balStr = snap[4].replace(",", "");
        try {
            BigDecimal bal = new BigDecimal(balStr);
            if (bal.compareTo(BigDecimal.ZERO) > 0) {
                return bal.multiply(new BigDecimal("0.10")).setScale(2, RoundingMode.HALF_UP);
            }
        } catch (Exception ignored) {
        }
       return new BigDecimal("500.00");
    }
}