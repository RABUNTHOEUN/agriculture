package com.thoeun.agriculture.finance;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.exceptions.AlreadyExistsException;
import com.thoeun.agriculture.exceptions.BadRequestException;
import org.springframework.stereotype.Service;

@Service
public class CustomerService extends CrudService<Customer> {

    private final CustomerRepository customers;
    private final InvoiceRepository invoices;
    private final com.thoeun.agriculture.market.SalesOrderRepository orders;

    public CustomerService(CustomerRepository repository, InvoiceRepository invoices, com.thoeun.agriculture.market.SalesOrderRepository orders) {
        super(repository, Customer.class, "Customer");
        this.customers = repository;
        this.invoices = invoices;
        this.orders = orders;
    }

    @Override
    protected void validate(Customer incoming, Customer existing) {
        boolean renamed = existing == null || !existing.getName().equalsIgnoreCase(incoming.getName());
        if (renamed && customers.existsByNameIgnoreCase(incoming.getName())) {
            throw new AlreadyExistsException("A customer named " + incoming.getName() + " already exists");
        }
        if (incoming.getCustomerType() == null) {
            incoming.setCustomerType(Customer.CustomerType.INDIVIDUAL);
        }
    }

    @Override
    protected void beforeDelete(Customer customer) {
        if (invoices.existsByCustomer(customer) || orders.existsByCustomer(customer)) {
            throw new BadRequestException("This customer has invoices or orders, so it can't be deleted");
        }
    }
}
