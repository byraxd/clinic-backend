package com.clinic.visittracker.config

import spock.lang.Specification

class RabbitConfigSpec extends Specification {

    def 'declares the durable visit.events topic exchange'() {
        when:
        def exchange = new RabbitConfig().visitEventsExchange()

        then:
        exchange.name == 'visit.events'
        exchange.type == 'topic'
        exchange.durable
        !exchange.autoDelete
    }
}
