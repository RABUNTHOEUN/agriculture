package com.thoeun.agriculture.livestockcare;

import com.thoeun.agriculture.crud.CrudController;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("${api.prefix}/vaccinations")
public class VaccinationController extends CrudController<Vaccination> {

    public VaccinationController(VaccinationService service) {
        super(service, "Vaccination");
    }
}
