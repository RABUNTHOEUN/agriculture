package com.thoeun.agriculture.market;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.exceptions.AlreadyExistsException;
import com.thoeun.agriculture.exceptions.BadRequestException;
import com.thoeun.agriculture.finance.Invoice;
import com.thoeun.agriculture.finance.InvoiceItem;
import com.thoeun.agriculture.finance.InvoiceItemService;
import com.thoeun.agriculture.finance.InvoiceService;
import com.thoeun.agriculture.stock.StockMovement;
import com.thoeun.agriculture.stock.StockService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

/**
 * Customer orders: numbered automatically; delivering takes stock-linked products out of stock
 * (and moving away from delivered puts them back); an order can become an invoice once.
 */
@Service
public class SalesOrderService extends CrudService<SalesOrder> {

    private final SalesOrderRepository orders;
    private final OrderItemRepository items;
    private final StockService stock;
    private final InvoiceService invoices;
    private final InvoiceItemService invoiceItems;

    public SalesOrderService(SalesOrderRepository repository, OrderItemRepository items, StockService stock,
                             InvoiceService invoices, InvoiceItemService invoiceItems) {
        super(repository, SalesOrder.class, "Order");
        this.orders = repository;
        this.items = items;
        this.stock = stock;
        this.invoices = invoices;
        this.invoiceItems = invoiceItems;
    }

    @Override
    protected void validate(SalesOrder incoming, SalesOrder existing) {
        if (incoming.getOrderNumber() == null || incoming.getOrderNumber().isBlank()) {
            incoming.setOrderNumber(existing != null ? existing.getOrderNumber() : nextNumber());
        }
        boolean renumbered = existing == null || !existing.getOrderNumber().equalsIgnoreCase(incoming.getOrderNumber());
        if (renumbered && orders.existsByOrderNumber(incoming.getOrderNumber())) {
            throw new AlreadyExistsException("Order " + incoming.getOrderNumber() + " already exists");
        }
        if (incoming.getStatus() == null) {
            incoming.setStatus(existing != null ? existing.getStatus() : SalesOrder.OrderStatus.PENDING);
        }
        if (incoming.getDeliveryDate() != null && incoming.getDeliveryDate().isBefore(incoming.getOrderDate())) {
            throw new BadRequestException("The delivery date can't be before the order date");
        }
        if (incoming.getStatus() == SalesOrder.OrderStatus.DELIVERED && incoming.getDeliveryDate() == null) {
            incoming.setDeliveryDate(LocalDate.now());
        }
    }

    @Override
    protected void afterCreate(SalesOrder saved) {
        if (saved.getStatus() == SalesOrder.OrderStatus.DELIVERED) {
            moveStock(saved, -1);
        }
    }

    @Override
    protected void afterUpdate(SalesOrder saved, SalesOrder previous) {
        boolean was = previous.getStatus() == SalesOrder.OrderStatus.DELIVERED;
        boolean is = saved.getStatus() == SalesOrder.OrderStatus.DELIVERED;
        if (!was && is) {
            moveStock(saved, -1);
        } else if (was && !is) {
            moveStock(saved, 1);
        }
    }

    @Override
    protected void beforeDelete(SalesOrder order) {
        if (order.getStatus() == SalesOrder.OrderStatus.DELIVERED) {
            moveStock(order, 1);
        }
    }

    @Override
    protected Set<String> notEditable() {
        return Set.of("total", "invoiceId");
    }

    /** Creates an invoice with the order's lines (once). */
    @Transactional
    public Invoice createInvoice(Long orderId) {
        SalesOrder order = get(orderId);
        if (order.getInvoiceId() != null) {
            throw new AlreadyExistsException("This order already has an invoice");
        }
        if (order.getStatus() == SalesOrder.OrderStatus.CANCELLED) {
            throw new BadRequestException("This order is cancelled");
        }
        List<OrderItem> lines = items.findBySalesOrder(order);
        if (lines.isEmpty()) {
            throw new BadRequestException("Add items to the order first");
        }
        Invoice invoice = new Invoice();
        invoice.setFarm(order.getFarm());
        invoice.setCustomer(order.getCustomer());
        invoice.setIssueDate(LocalDate.now());
        invoice.setDueDate(LocalDate.now().plusDays(30));
        invoice.setNotes("Order " + order.getOrderNumber());
        Invoice created = invoices.create(invoice);
        for (OrderItem line : lines) {
            InvoiceItem item = new InvoiceItem();
            item.setInvoice(created);
            item.setDescription(line.getProduct().getName());
            item.setQuantity(line.getQuantity());
            item.setUnit(line.getProduct().getUnit());
            item.setUnitPrice(line.getUnitPrice());
            invoiceItems.create(item);
        }
        order.setInvoiceId(created.getInvoiceId());
        orders.save(order);
        return invoices.get(created.getInvoiceId());
    }

    /** Recomputes the order total from its lines. */
    public void recalculate(SalesOrder order) {
        order.setTotal(items.findBySalesOrder(order).stream().map(OrderItem::getLineTotal).reduce(BigDecimal.ZERO, BigDecimal::add));
        orders.save(order);
    }

    /** sign -1 takes the order's stock-linked products out of stock, +1 puts them back. */
    void moveStock(SalesOrder order, int sign) {
        for (OrderItem line : items.findBySalesOrder(order)) {
            moveLine(order, line, sign);
        }
    }

    void moveLine(SalesOrder order, OrderItem line, int sign) {
        var item = line.getProduct().getInventory();
        if (item == null) {
            return;
        }
        BigDecimal delta = sign < 0 ? line.getQuantity().negate() : line.getQuantity();
        stock.record(item, delta, StockMovement.Source.ORDER, order.getSalesOrderId(), order.getDeliveryDate(),
                (sign < 0 ? "Delivered: order " : "Order changed: ") + order.getOrderNumber());
    }

    private String nextNumber() {
        long n = orders.count() + 1;
        String number;
        do {
            number = String.format("SO-%04d", n++);
        } while (orders.existsByOrderNumber(number));
        return number;
    }
}
