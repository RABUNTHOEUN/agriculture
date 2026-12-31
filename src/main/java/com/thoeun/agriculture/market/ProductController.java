package com.thoeun.agriculture.market;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/products")
public class ProductController extends CrudController<Product> {

    public ProductController(ProductService service) {
        super(service, "Product");
    }
}
