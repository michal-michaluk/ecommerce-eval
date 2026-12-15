```mermaid
gantt
    dateFormat YYYY-MM-DD HH:mm
    axisFormat %d.%m %H:%M
    tickInterval 1hour
    section 1. Contract surface
    kernel-contracts :t1, 2026-11-30 19:27, 7m
    basket-archive :t2, after t1, 10m
    error-contract :t3, after t2, 14m
    section 2. Checkout core
    checkout-process :t4, after t3, 13m
    delivery-catalogue :t5, after t4, 8m
    payment-confirmation :t6, after t5, 15m
    offer-price-read :t7, after t6, 9m
    crm-customer-data :t8, after t7, 5m
    section 3. Intake
    checkout-intake :t9, after t8, 13m
    section 4. Calculations and decisions
    checkout-repricing :t10, after t9, 11m
    delivery-methods-policy :t11, after t10, 8m
    order-composition :t12, after t11, 12m
    section 5. Guard
    checkout-guard :t13, after t12, 9m
    section 6. Handover
    order-handover :t14, after t13, 16m
    section 7. HTTP API
    checkout-http-api :t15, after t14, 34m
    section 8. Contract on the cluster
    prove-harness :t16, after t15, 8m
    prove-contract :t17, after t16, 106m
    service-gates :t18, after t17, 55m
    section 9. Prove of done
    prove-dod :t19, after t18, 59m
    section 10. Evidence
    documentation :t20, after t19, 24m
    demo-recording :t21, after t20, 34m
    review-branch :t22, after t21, 6m
```
