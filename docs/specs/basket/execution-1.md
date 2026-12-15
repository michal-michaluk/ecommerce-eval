```mermaid
gantt
    dateFormat YYYY-MM-DD HH:mm
    axisFormat %d.%m %H:%M
    tickInterval 1hour
    title basket implementation plan — measured node durations
    section Prepare the service
    scaffold-shopping :t1, 2026-11-26 20:55, 30m
    section Identity and money
    customer-security :t2, after t1, 29m
    kernel-money :t3, after t2, 8m
    section The basket
    basket-editor :t4, after t3, 31m
    section Calculations and decisions
    basket-price-calculation :t5, after t4, 11m
    basket-availability-decision :t6, after t5, 11m
    basket-delivery-estimate :t7, after t6, 11m
    section Offer read and handover
    offer-catalog-port :t8, after t7, 24m
    checkout-handover :t9, after t8, 41m
    section HTTP API
    basket-http-api :t10, after t9, 31m
    section Contract on the cluster
    prove-harness :t11, after t10, 16m
    prove-contract :t12, after t11, 36m
    service-gates :t13, after t12, 55m
    section Prove of done
    prove-dod :t14, after t13, 38m
    section Evidence
    documentation :t15, after t14, 42m
    review-branch :t16, after t15, 77m
```
