package com.clinic.visittracker.messaging

import spock.lang.Specification

class VisitEventsTopologySpec extends Specification {

    def 'exposes the CONTRACTS.md exchange and routing key names'() {
        expect:
        VisitEventsTopology.EXCHANGE == 'visit.events'
        VisitEventsTopology.ROUTING_KEY_VISIT_COMPLETED == 'visit.completed'
    }
}
