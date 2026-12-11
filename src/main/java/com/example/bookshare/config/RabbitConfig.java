package com.example.bookshare.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * MQ 拓扑：3 个直连交换机、6 个队列、6 个路由键（T-901）。
 *
 * <p>延迟队列不安装 delayed-message 插件，改用"消息级 TTL + 死信转发"实现：
 * 消息先进入 {@code book.borrow.delay.queue}，过期后由 broker 按
 * {@code x-dead-letter-routing-key=borrow.overdue} 转发到逾期队列。
 * 消费端必须按记录状态幂等处理，因为延迟消息可能重复投递。
 */
@Configuration
public class RabbitConfig {

    public static final String BOOK_EXCHANGE = "book.events";
    public static final String DELAY_EXCHANGE = "book.delay";
    public static final String DEAD_EXCHANGE = "book.dead";

    public static final String APPLY_QUEUE = "book.borrow.apply.queue";
    public static final String AUDIT_QUEUE = "book.borrow.audit.queue";
    public static final String VIEW_QUEUE = "book.view.queue";
    public static final String DELAY_QUEUE = "book.borrow.delay.queue";
    public static final String OVERDUE_QUEUE = "book.borrow.overdue.queue";
    public static final String DEAD_QUEUE = "book.dead.queue";

    public static final String APPLY_KEY = "borrow.apply";
    public static final String AUDIT_KEY = "borrow.audit";
    public static final String VIEW_KEY = "book.view";
    public static final String DELAY_KEY = "borrow.delay";
    public static final String OVERDUE_KEY = "borrow.overdue";
    public static final String DEAD_KEY = "book.dead";

    @Bean
    public DirectExchange bookExchange() {
        return new DirectExchange(BOOK_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange delayExchange() {
        return new DirectExchange(DELAY_EXCHANGE, true, false);
    }

    @Bean
    public DirectExchange deadExchange() {
        return new DirectExchange(DEAD_EXCHANGE, true, false);
    }

    @Bean
    public Queue applyQueue() {
        return QueueBuilder.durable(APPLY_QUEUE).deadLetterExchange(DEAD_EXCHANGE)
                .deadLetterRoutingKey(DEAD_KEY).build();
    }

    @Bean
    public Queue auditQueue() {
        return QueueBuilder.durable(AUDIT_QUEUE).deadLetterExchange(DEAD_EXCHANGE)
                .deadLetterRoutingKey(DEAD_KEY).build();
    }

    @Bean
    public Queue viewQueue() {
        return QueueBuilder.durable(VIEW_QUEUE).deadLetterExchange(DEAD_EXCHANGE)
                .deadLetterRoutingKey(DEAD_KEY).build();
    }

    /**
     * 延迟队列自身不绑定消费者，只负责在 TTL 到期后把消息转进逾期队列。
     */
    @Bean
    public Queue delayQueue() {
        return QueueBuilder.durable(DELAY_QUEUE)
                .deadLetterExchange(BOOK_EXCHANGE)
                .deadLetterRoutingKey(OVERDUE_KEY)
                .build();
    }

    @Bean
    public Queue overdueQueue() {
        return QueueBuilder.durable(OVERDUE_QUEUE).deadLetterExchange(DEAD_EXCHANGE)
                .deadLetterRoutingKey(DEAD_KEY).build();
    }

    @Bean
    public Queue deadQueue() {
        return QueueBuilder.durable(DEAD_QUEUE).build();
    }

    @Bean
    public Binding applyBinding() {
        return BindingBuilder.bind(applyQueue()).to(bookExchange()).with(APPLY_KEY);
    }

    @Bean
    public Binding auditBinding() {
        return BindingBuilder.bind(auditQueue()).to(bookExchange()).with(AUDIT_KEY);
    }

    @Bean
    public Binding viewBinding() {
        return BindingBuilder.bind(viewQueue()).to(bookExchange()).with(VIEW_KEY);
    }

    @Bean
    public Binding overdueBinding() {
        return BindingBuilder.bind(overdueQueue()).to(bookExchange()).with(OVERDUE_KEY);
    }

    @Bean
    public Binding delayBinding() {
        return BindingBuilder.bind(delayQueue()).to(delayExchange()).with(DELAY_KEY);
    }

    @Bean
    public Binding deadBinding() {
        return BindingBuilder.bind(deadQueue()).to(deadExchange()).with(DEAD_KEY);
    }

    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    /**
     * 开启 confirm 与 return：路由失败或被 broker 拒收时写错误日志，避免消息静默丢失。
     */
    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory,
                                         MessageConverter jsonMessageConverter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(jsonMessageConverter);
        template.setMandatory(true);
        template.setConfirmCallback((correlation, ack, cause) -> {
            if (!ack) {
                org.slf4j.LoggerFactory.getLogger(RabbitTemplate.class)
                        .error("MQ 消息未被确认: correlation={}, cause={}", correlation, cause);
            }
        });
        template.setReturnsCallback(returned -> org.slf4j.LoggerFactory.getLogger(RabbitTemplate.class)
                .error("MQ 路由失败: exchange={}, routingKey={}, replyText={}",
                        returned.getExchange(), returned.getRoutingKey(), returned.getReplyText()));
        return template;
    }
}
