package com.thoeun.agriculture.market;

import com.thoeun.agriculture.crud.CrudService;
import com.thoeun.agriculture.exceptions.BadRequestException;
import org.springframework.stereotype.Service;

import java.util.Objects;

@Service
public class ProductService extends CrudService<Product> {

    private final OrderItemRepository orderItems;

    public ProductService(ProductRepository repository, OrderItemRepository orderItems) {
        super(repository, Product.class, "Product");
        this.orderItems = orderItems;
    }

    @Override
    protected void validate(Product incoming, Product existing) {
        if (incoming.getInventory() != null && !Objects.equals(incoming.getInventory().getFarmId(), incoming.getFarmId())) {
            throw new BadRequestException("That stock item belongs to a different farm");
        }
        if (incoming.getCategory() == null) {
            incoming.setCategory(Product.ProductCategory.OTHER);
        }
        if (incoming.getUnit() == null && incoming.getInventory() != null) {
            incoming.setUnit(incoming.getInventory().getUnit());
        }
    }

    @Override
    protected void beforeDelete(Product product) {
        if (orderItems.existsByProduct(product)) {
            throw new BadRequestException("This product is on orders, so it can't be deleted; unpublish it instead");
        }
    }
}
