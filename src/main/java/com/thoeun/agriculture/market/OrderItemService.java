package com.thoeun.agriculture.market;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.exceptions.BadRequestException;
import org.springframework.stereotype.Service;

import java.util.Objects;

/** Order lines: price defaults to the product's; totals follow; delivered orders move stock right away. */
@Service
public class OrderItemService extends CrudService<OrderItem> {

    private final SalesOrderService orders;

    public OrderItemService(OrderItemRepository repository, SalesOrderService orders) {
        super(repository, OrderItem.class, "Order item");
        this.orders = orders;
    }

    @Override
    protected void validate(OrderItem incoming, OrderItem existing) {
        SalesOrder order = incoming.getSalesOrder();
        if (order.getStatus() == SalesOrder.OrderStatus.CANCELLED) {
            throw new BadRequestException("This order is cancelled");
        }
        if (!Objects.equals(incoming.getProduct().getFarmId(), order.getFarmId())) {
            throw new BadRequestException("That product belongs to a different farm");
        }
        if (incoming.getUnitPrice() == null) {
            incoming.setUnitPrice(incoming.getProduct().getPrice());
        }
        incoming.setLineTotal(incoming.getQuantity().multiply(incoming.getUnitPrice()));
    }

    @Override
    protected void afterCreate(OrderItem saved) {
        if (delivered(saved)) {
            orders.moveLine(saved.getSalesOrder(), saved, -1);
        }
        orders.recalculate(saved.getSalesOrder());
    }

    @Override
    protected void afterUpdate(OrderItem saved, OrderItem previous) {
        if (delivered(previous)) {
            orders.moveLine(previous.getSalesOrder(), previous, 1);
        }
        if (delivered(saved)) {
            orders.moveLine(saved.getSalesOrder(), saved, -1);
        }
        orders.recalculate(saved.getSalesOrder());
        if (!Objects.equals(previous.getSalesOrderId(), saved.getSalesOrderId())) {
            orders.recalculate(previous.getSalesOrder());
        }
    }

    @Override
    protected void afterDelete(OrderItem item) {
        if (delivered(item)) {
            orders.moveLine(item.getSalesOrder(), item, 1);
        }
        orders.recalculate(item.getSalesOrder());
    }

    private static boolean delivered(OrderItem item) {
        return item.getSalesOrder().getStatus() == SalesOrder.OrderStatus.DELIVERED;
    }
}
