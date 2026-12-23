package com.bank.t24.sms;

import javax.jms.Connection;
import javax.jms.ConnectionFactory;
import javax.jms.MessageProducer;
import javax.jms.Queue;
import javax.jms.Session;
import javax.jms.TextMessage;
import javax.naming.InitialContext;

public class T24SmsJmsProducer {

    public static String publishSmsAlert(final String jsonPayload) {
        try {
            // Run on a separate thread outside T24's JTA/XA transaction context
            Thread senderThread = new Thread(new Runnable() {
                @Override
                public void run() {
                    Connection connection = null;
                    Session session = null;
                    try {
                        InitialContext ctx = new InitialContext();
                        ConnectionFactory cf = (ConnectionFactory) ctx.lookup("java:/ConnectionFactory");
                        Queue queue = (Queue) ctx.lookup("java:/queue/t24SmsOutboundQueue");

                        connection = cf.createConnection();
                        session = connection.createSession(false, Session.AUTO_ACKNOWLEDGE);
                        MessageProducer producer = session.createProducer(queue);

                        TextMessage message = session.createTextMessage(jsonPayload);
                        producer.send(message);
                    } catch (Exception e) {
                        e.printStackTrace();
                    } finally {
                        try { if (session != null) session.close(); } catch (Exception ignored) {}
                        try { if (connection != null) connection.close(); } catch (Exception ignored) {}
                    }
                }
            });
            senderThread.start();
            return "SUCCESS";
        } catch (Exception e) {
            return "ERROR: " + e.getMessage();
        }
    }
}
