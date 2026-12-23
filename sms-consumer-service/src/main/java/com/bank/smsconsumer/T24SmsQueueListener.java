package com.bank.smsconsumer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jms.annotation.JmsListener;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.util.Collections;

@Component
public class T24SmsQueueListener {

    private static final Logger log = LoggerFactory.getLogger(T24SmsQueueListener.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RestTemplate restTemplate = new RestTemplate();

    @Value("${africastalking.enabled}")
    private boolean atEnabled;

    @Value("${africastalking.username}")
    private String atUsername;

    @Value("${africastalking.api-key}")
    private String atApiKey;

    @Value("${africastalking.url}")
    private String atUrl;

    @JmsListener(destination = "t24SmsOutboundQueue")
    public void receiveT24SmsAlert(String jsonPayload) {
        try {
            JsonNode node = objectMapper.readTree(jsonPayload);
            String eventId = node.path("eventId").asText();
            String to = node.path("to").asText();
            String message = node.path("message").asText();

            log.info("==================================================");
            log.info("REAL-TIME T24 SMS ALERT DRAINED FROM JBOSS QUEUE");
            log.info("Ref     : {}", eventId);
            log.info("To      : {}", to);
            log.info("Message : {}", message);
            log.info("==================================================");

            if (atEnabled) {
                dispatchToAfricasTalking(to, message);
            }
        } catch (Exception e) {
            log.error("Failed to process T24 SMS payload: {}", jsonPayload, e);
        }
    }

    private void dispatchToAfricasTalking(String to, String message) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        headers.setAccept(Collections.singletonList(MediaType.APPLICATION_JSON));
        headers.set("apiKey", atApiKey);

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("username", atUsername);
        body.add("from", "13394");
        body.add("to", to);
        body.add("message", message);

        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(body, headers);
        ResponseEntity<String> response = restTemplate.postForEntity(atUrl, request, String.class);
        log.info("Africa's Talking Gateway Response: {}", response.getBody());
    }
}
