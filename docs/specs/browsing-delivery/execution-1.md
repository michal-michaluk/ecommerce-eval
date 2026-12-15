```mermaid
gantt
    dateFormat YYYY-MM-DD HH:mm
    axisFormat %d.%m %H:%M
    tickInterval 1hour
    section 1. Contracts
    shared-offer-model :t1, 2026-12-03 20:23, 9m
    delivery-configuration :t2, after t1, 8m
    provider-mock :t3, after t2, 6m
    section 2. Calculation
    delivery-estimate :t4, after t3, 13m
    quoted-eta :t5, after t4, 10m
    section 3. Browsing slice
    browsing-slice :t6, after t5, 11m
    browsing-reads :t7, after t6, 18m
    result-set :t8, after t7, 15m
    browsing-http-api :t9, after t8, 21m
    section 4. Slice integration
    basket-estimate :t10, after t9, 34m
    checkout-offer-read :t11, after t10, 15m
    basket-handoff :t12, after t11, 11m
    section 5. Contract on the cluster
    prove-harness :t13, after t12, 12m
    prove-contract :t14, after t13, 29m
    service-gates :t15, after t14, 6m
    section 6. Prove of done
    prove-dod :t16, after t15, 9m
    section 7. Evidence
    documentation :t17, after t16, 24m
    demo-recording :t18, after t17, 128m
    review-branch :t19, after t18, 5m
```
