package com.bank.smsconsumer;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jms.annotation.EnableJms;
import org.springframework.jms.config.DefaultJmsListenerContainerFactory;
import org.springframework.jms.connection.UserCredentialsConnectionFactoryAdapter;

import javax.jms.ConnectionFactory;
import javax.naming.Context;
import javax.naming.InitialContext;
import java.util.Properties;

@Configuration
@EnableJms
public class JmsConfig {

    @Bean
    public ConnectionFactory jbossConnectionFactory() throws Exception {
        Properties props = new Properties();
        props.put(Context.INITIAL_CONTEXT_FACTORY, "org.wildfly.naming.client.WildFlyInitialContextFactory");
        props.put(Context.PROVIDER_URL, "remote+http://localhost:8085");
        props.put(Context.SECURITY_PRINCIPAL, "smsuser");
        props.put(Context.SECURITY_CREDENTIALS, "SmsPass123!");

        InitialContext ctx = new InitialContext(props);
        ConnectionFactory targetCf = (ConnectionFactory) ctx.lookup("jms/RemoteConnectionFactory");

        UserCredentialsConnectionFactoryAdapter adapter = new UserCredentialsConnectionFactoryAdapter();
        adapter.setTargetConnectionFactory(targetCf);
        adapter.setUsername("smsuser");
        adapter.setPassword("SmsPass123!");
        return adapter;
    }

    @Bean
    public DefaultJmsListenerContainerFactory jmsListenerContainerFactory(ConnectionFactory jbossConnectionFactory) {
        DefaultJmsListenerContainerFactory factory = new DefaultJmsListenerContainerFactory();
        factory.setConnectionFactory(jbossConnectionFactory);
        factory.setConcurrency("1-2");
        return factory;
    }
}
