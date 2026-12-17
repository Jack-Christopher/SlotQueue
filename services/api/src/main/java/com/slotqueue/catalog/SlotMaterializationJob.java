package com.slotqueue.catalog;

import com.slotqueue.tenant.Tenant;
import com.slotqueue.tenant.TenantRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Component
@ConditionalOnProperty(name = "slotqueue.scheduler-enabled", havingValue = "true")
public class SlotMaterializationJob {

    private final ResourceRepository resourceRepository;
    private final TenantRepository tenantRepository;
    private final SlotMaterializer materializer;

    public SlotMaterializationJob(ResourceRepository resourceRepository,
                                  TenantRepository tenantRepository,
                                  SlotMaterializer materializer) {
        this.resourceRepository = resourceRepository;
        this.tenantRepository = tenantRepository;
        this.materializer = materializer;
    }

    @Scheduled(cron = "0 0 2 * * *")
    @Transactional
    public void fillHorizons() {
        List<Tenant> tenants = tenantRepository.findAll();
        for (Tenant tenant : tenants) {
            for (Resource resource : resourceRepository.findByTenantId(tenant.getId())) {
                if (!Boolean.TRUE.equals(resource.getActive())) continue;
                LocalDateTime now = LocalDateTime.now(tenant.zoneId());
                materializer.materialize(resource, now, now.plusDays(14), tenant.zoneId());
            }
        }
    }
}
