package com.bank.smsconsumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.stereotype.Service;

import javax.jms.ConnectionFactory;
import javax.jms.Message;
import javax.jms.TextMessage;
import java.util.UUID;

@Service
public class T24OfsClient {

    private static final Logger log = LoggerFactory.getLogger(T24OfsClient.class);
    private final JmsTemplate jmsTemplate;

    public T24OfsClient(ConnectionFactory jbossConnectionFactory) {
        this.jmsTemplate = new JmsTemplate(jbossConnectionFactory);
        this.jmsTemplate.setReceiveTimeout(15000); // 15-second timeout for T24 OFS reply
    }

    public String sendOfsRequest(String ofsRequest) {
        final String correlationId = UUID.randomUUID().toString();
        log.info("--> Sending OFS [CorrID={}]: {}", correlationId, ofsRequest);

        jmsTemplate.send("t24BROWSERQueue", session -> {
            TextMessage msg = session.createTextMessage(ofsRequest);
            msg.setJMSCorrelationID(correlationId);
            return msg;
        });

        Message reply = jmsTemplate.receiveSelected("t24BROWSERReplyQueue", "JMSCorrelationID = '" + correlationId + "'");
        if (reply instanceof TextMessage) {
            try {
                String responseText = ((TextMessage) reply).getText();
                log.info("<-- Received OFS Reply: {}", responseText);
                return responseText;
            } catch (Exception e) {
                throw new RuntimeException("Error reading OFS reply", e);
            }
        }
        return "ERROR: Timed out waiting for T24 OFS response";
    }
}
