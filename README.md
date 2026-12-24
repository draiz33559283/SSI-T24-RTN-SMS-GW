# SSI-T24-RTN-SMS-GW
Temenos Transact (T24) R20 Omnichannel Banking Suite: Real-Time SMS Gateway & Interactive USSD Mobile Banking

Author: Denish Omondi Osongo (draiz33559283) - STRAJ SOLUTIONS Inc.

- t24-routines/: InfoBasic (jBC) AUTH.ROUTINE (SSI.V.SMS.JMS.PUBLISH.b) attached to FUNDS.TRANSFER,SSI.SMS
- t24-jms-producer/: Non-XA asynchronous CALLJ Java producer (T24SmsJmsProducer.java)
- sms-consumer-service/: Spring Boot JMS SMS Listener + Interactive USSD Banking Gateway (/api/ussd/callback) over T24 OFS
