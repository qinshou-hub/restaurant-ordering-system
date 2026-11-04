package com.restaurant.backend.dining;

import com.restaurant.backend.reorder.BoughtRepository;
import com.restaurant.backend.restaurant.RestaurantContext;
import jakarta.persistence.EntityManager;
import java.util.*;
import org.springframework.stereotype.Repository;

@Repository
public class DiningHistory {
  private final EntityManager em;

  public DiningHistory(EntityManager em) {
    this.em = em;
  }

  public DiningBill latest(Long user) {
    return em.createQuery(
            "select b from DiningBill b where b.restaurantId=:r and b.state in ('SETTLED','CLOSED') and exists(select l.id from DiningLine l where l.batch.bill=b and l.batch.submittedBy=:u and l.batch.state='SERVED' and l.quantity>l.returnedQuantity) order by b.settledAt desc,b.id desc",
            DiningBill.class)
        .setParameter("r", RestaurantContext.requireId())
        .setParameter("u", user)
        .setMaxResults(1)
        .getResultStream()
        .findFirst()
        .orElse(null);
  }

  public DiningBill owned(Long id, Long user) {
    return em.createQuery(
            "select b from DiningBill b where b.restaurantId=:r and b.id=:id and b.state in ('SETTLED','CLOSED') and exists(select l.id from DiningLine l where l.batch.bill=b and l.batch.submittedBy=:u and l.batch.state='SERVED' and l.quantity>l.returnedQuantity)",
            DiningBill.class)
        .setParameter("r", RestaurantContext.requireId())
        .setParameter("u", user)
        .setParameter("id", id)
        .getResultStream()
        .findFirst()
        .orElse(null);
  }

  public List<BoughtRepository.Count> counts(Long user) {
    return em.createQuery(
            "select new com.restaurant.backend.reorder.BoughtRepository$Count(l.dishId,count(distinct b.id),max(b.settledAt)) from DiningLine l join l.batch bt join bt.bill b where b.restaurantId=:r and b.state in ('SETTLED','CLOSED') and bt.submittedBy=:u and l.batch.state='SERVED' and l.quantity>l.returnedQuantity group by l.dishId order by max(b.settledAt) desc",
            BoughtRepository.Count.class)
        .setParameter("r", RestaurantContext.requireId())
        .setParameter("u", user)
        .setMaxResults(30)
        .getResultList();
  }

  public List<DiningLine> lines(Long id, Long user) {
    return em.createQuery(
            "select l from DiningLine l where l.batch.bill.restaurantId=:r and l.batch.bill.id=:id and l.batch.bill.state in ('SETTLED','CLOSED') and l.batch.submittedBy=:u and l.batch.state='SERVED' and l.quantity>l.returnedQuantity order by l.id",
            DiningLine.class)
        .setParameter("r", RestaurantContext.requireId())
        .setParameter("u", user)
        .setParameter("id", id)
        .setMaxResults(101)
        .getResultList();
  }
}
