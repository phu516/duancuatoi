package com.example.demo;

import com.example.demo.dto.request.*;
import com.example.demo.entity.enums.*;
import com.example.demo.exception.ApiException;
import com.example.demo.repository.*;
import com.example.demo.security.ShopPrincipal;
import com.example.demo.service.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.json.JsonMapper;
import java.math.BigDecimal;
import java.net.*;
import java.net.http.*;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

/** Local in-memory database; no Render credentials or external database writes. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
    "app.admin.email=intake-admin@example.test","app.admin.password=IntakeTest123!",
    "app.orders.expiry-enabled=false","logging.level.root=WARN",
    "spring.datasource.url=jdbc:h2:mem:intake;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
    "spring.datasource.username=sa","spring.datasource.password=",
    "spring.flyway.enabled=false","spring.sql.init.mode=always",
    "spring.sql.init.schema-locations=classpath:db/migration/postgresql/V1__account_catalog.sql,classpath:db/migration/postgresql/V2__legacy_pet_shop_tables.sql"})
class AdminPetIntakeIntegrationTests {
    @Autowired AdminPetIntakeService intake;
    @Autowired ProductService products;
    @Autowired ShopRepository db;
    @Autowired UserRepository users;
    @Autowired JsonMapper json;
    @LocalServerPort int port;
    @BeforeEach void admin() {
        if(db.count("SELECT COUNT(*) FROM categories")==0) db.insert("INSERT INTO categories(name) VALUES (?)","Danh mục kiểm thử");
        var p=ShopPrincipal.of(users.findByEmail("intake-admin@example.test").orElseThrow());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(p,null,p.getAuthorities()));
    }
    @AfterEach void clear(){SecurityContextHolder.clearContext();}
    ProductCreateRequest product(String name) {
        long category=((Number)db.one("SELECT id FROM categories ORDER BY id LIMIT 1").get("id")).longValue();
        return new ProductCreateRequest(category,ProductType.pet,name,"Hồ sơ kiểm thử",new BigDecimal("1500000"),1,"/images/products/meo-muop-mit.webp");
    }
    PetCreateRequest pet(){var p=new PetCreateRequest();p.setBreed("Mèo mướp");return p;}
    HealthRecordCreateRequest health(){return new HealthRecordCreateRequest(LocalDate.now(ZoneOffset.UTC),"Khám tổng quát","Khỏe mạnh","Bác sĩ kiểm thử");}
    @Test void createsPetAndHealthThenAppendsAnotherVisit() {
        String name="Intake "+UUID.randomUUID();
        long id=intake.save("new",null,null,product(name),pet(),health());
        var row=db.one("SELECT p.name,p.stock_quantity,p.is_active FROM pets t JOIN products p ON p.id=t.product_id WHERE t.id=?",id);
        assertEquals(name,row.get("name"));assertEquals(1,((Number)row.get("stock_quantity")).intValue());assertEquals(false,row.get("is_active"));
        intake.save("existing",id,null,null,null,health());
        assertEquals(2,db.count("SELECT COUNT(*) FROM pet_health_records WHERE pet_id=?",id));
    }
    @Test void futureHealthDateRollsBackProductPetAndOpeningStock() {
        String name="Rollback "+UUID.randomUUID();
        long before=db.count("SELECT COUNT(*) FROM inventory_movements");
        var invalid=new HealthRecordCreateRequest(LocalDate.now(ZoneOffset.UTC).plusDays(2),"Khám",null,null);
        assertThrows(ApiException.class,()->intake.save("new",null,null,product(name),pet(),invalid));
        assertEquals(0,db.count("SELECT COUNT(*) FROM products WHERE name=?",name));
        assertEquals(before,db.count("SELECT COUNT(*) FROM inventory_movements"));
    }
    @Test void attachesOnlyOnePetToDraftAndAllowsHealthLater() {
        long productId=products.create(product("Draft "+UUID.randomUUID())).id();
        long id=intake.save("product",null,productId,null,pet(),null);
        assertEquals(0,db.count("SELECT COUNT(*) FROM pet_health_records WHERE pet_id=?",id));
        assertThrows(ApiException.class,()->intake.save("product",null,productId,null,pet(),null));
        assertEquals(1,db.count("SELECT COUNT(*) FROM pets WHERE product_id=?",productId));
    }
    @Test void rejectsNonAdmin() {
        var u=users.findByEmail("intake-admin@example.test").orElseThrow();
        var p=new ShopPrincipal(u.getId(),u.getEmail(),"",Role.customer,true,u.getSessionVersion());
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(p,null,p.getAuthorities()));
        assertThrows(ApiException.class,()->intake.choices());
        assertThrows(ApiException.class,()->intake.save("new",null,null,product("Forbidden"),pet(),null));
    }
    @Test void rendersAllModesAndRetainsInvalidProductInput() throws Exception {
        var client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();
        String base="http://localhost:"+port;
        var csrfResponse=client.send(HttpRequest.newBuilder(URI.create(base+"/api/v1/auth/csrf-token")).build(),HttpResponse.BodyHandlers.ofString());
        String token=json.readTree(csrfResponse.body()).get("csrf_token").asText();
        var login=client.send(HttpRequest.newBuilder(URI.create(base+"/api/v1/auth/login")).header("Content-Type","application/json").header("X-CSRF-TOKEN",token)
            .POST(HttpRequest.BodyPublishers.ofString("{\"email\":\"intake-admin@example.test\",\"password\":\"IntakeTest123!\"}")).build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(200,login.statusCode());
        for(String mode:List.of("existing","new","product")){
            var page=client.send(HttpRequest.newBuilder(URI.create(base+"/admin/health/new?mode="+mode)).build(),HttpResponse.BodyHandlers.ofString());
            assertEquals(200,page.statusCode(),page.body());assertTrue(page.body().contains("name=\"mode\" value=\""+mode+"\""));
        }
        var editor=client.send(HttpRequest.newBuilder(URI.create(base+"/admin/products/new")).build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(200,editor.statusCode(),editor.body());assertTrue(editor.body().contains("data-product-stock"));
        var refreshed=client.send(HttpRequest.newBuilder(URI.create(base+"/api/v1/auth/csrf-token")).build(),HttpResponse.BodyHandlers.ofString());
        token=json.readTree(refreshed.body()).get("csrf_token").asText();
        var result=client.send(HttpRequest.newBuilder(URI.create(base+"/admin/products/create")).header("X-CSRF-TOKEN",token).header("Content-Type","application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString("categoryId=1&productType=pet&name=RetainedPet&price=-1&stockQuantity=0")).build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(200,result.statusCode(),result.body());assertTrue(result.body().contains("RetainedPet"));assertTrue(result.body().contains("value=\"1\""));
    }
}
