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
        assertThrows(ApiException.class,()->intake.createProduct(product(name),pet(),invalid,true));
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
        assertThrows(ApiException.class,()->products.listAdmin(new org.springframework.util.LinkedMultiValueMap<>()));
    }
    HttpClient loginClient() throws Exception {
        var client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();
        var csrf=client.send(HttpRequest.newBuilder(URI.create(base()+"/api/v1/auth/csrf-token")).build(),HttpResponse.BodyHandlers.ofString());
        String token=json.readTree(csrf.body()).get("csrf_token").asText();
        var login=client.send(HttpRequest.newBuilder(URI.create(base()+"/api/v1/auth/login")).header("Content-Type","application/json").header("X-CSRF-TOKEN",token)
            .POST(HttpRequest.BodyPublishers.ofString("{\"email\":\"intake-admin@example.test\",\"password\":\"IntakeTest123!\"}")).build(),HttpResponse.BodyHandlers.ofString());
        assertEquals(200,login.statusCode());return client;
    }
    String base(){return "http://localhost:"+port;}
    HttpResponse<String> get(HttpClient client,String path) throws Exception {
        return client.send(HttpRequest.newBuilder(URI.create(base()+path)).build(),HttpResponse.BodyHandlers.ofString());
    }
    HttpResponse<String> post(HttpClient client,String body) throws Exception {
        String token=json.readTree(get(client,"/api/v1/auth/csrf-token").body()).get("csrf_token").asText();
        return client.send(HttpRequest.newBuilder(URI.create(base()+"/admin/products/create")).header("X-CSRF-TOKEN",token).header("Content-Type","application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    String redirectPath(HttpResponse<String> response) {
        var uri=URI.create(response.headers().firstValue("Location").orElseThrow());
        return uri.getRawPath()+(uri.getRawQuery()==null?"":"?"+uri.getRawQuery());
    }
    @Test void redirectsOldCreationLinksAndRemovesDuplicatePetToolbar() throws Exception {
        var client=loginClient();
        var old=get(client,"/admin/health/new?mode=new");
        assertEquals(302,old.statusCode());assertEquals("/admin/products/new?productType=pet",redirectPath(old));
        var health=get(client,"/admin/health/new");assertEquals(200,health.statusCode(),health.body());
        assertFalse(health.body().contains("Tạo sản phẩm và hồ sơ cùng lúc"));
        var pets=get(client,"/admin/pets");assertEquals(200,pets.statusCode(),pets.body());
        assertFalse(pets.body().contains("+ Thêm thú cưng mới"));assertFalse(pets.body().contains("Bổ sung hồ sơ cho sản phẩm"));
        long draft=products.create(product("Legacy "+UUID.randomUUID())).id();
        var legacy=get(client,"/admin/health/new?mode=product&productId="+draft);
        assertEquals(302,legacy.statusCode());assertEquals("/admin/products/"+draft+"/pet/new",redirectPath(legacy));
        assertEquals(200,get(client,"/admin/products/"+draft+"/pet/new").statusCode());
    }
    @Test void productFormCreatesPetAndHealthAndShowsLinkedProfile() throws Exception {
        var client=loginClient();String name="WebPet"+UUID.randomUUID();
        var form=get(client,"/admin/products/new?productType=pet");assertEquals(200,form.statusCode(),form.body());
        assertTrue(form.body().contains("Hồ sơ thú cưng"));assertTrue(form.body().contains("name=\"breed\""));assertTrue(form.body().contains("name=\"recordDate\""));
        var result=post(client,"categoryId=1&productType=pet&name="+name+"&price=1500000&stockQuantity=0&breed=Tabby&recordDate="+LocalDate.now(ZoneOffset.UTC)+"&recordType=Checkup");
        assertEquals(302,result.statusCode(),result.body());
        var row=db.one("SELECT p.id,p.stock_quantity,p.is_active,t.id AS pet_id FROM products p JOIN pets t ON t.product_id=p.id WHERE p.name=?",name);
        assertEquals(1,((Number)row.get("stock_quantity")).intValue());assertEquals(true,row.get("is_active"));
        assertEquals(1,db.count("SELECT COUNT(*) FROM pet_health_records WHERE pet_id=?",row.get("pet_id")));
        assertEquals("/admin/products/"+row.get("id"),redirectPath(result));
        var detail=get(client,redirectPath(result));assertEquals(200,detail.statusCode(),detail.body());
        assertTrue(detail.body().contains("Xem hồ sơ pet"));
        var visitor=HttpClient.newHttpClient();
        assertTrue(get(visitor,"/").body().contains(name));
        assertTrue(get(visitor,"/products?keyword="+name).body().contains("/products/"+row.get("id")));
    }
    @Test void draftRemainsVisibleInAdminAllAndOnlyMatchesInactiveFilter() throws Exception {
        var client=loginClient();String name="Visibility"+UUID.randomUUID();
        var result=post(client,"categoryId=1&productType=pet&name="+name+"&price=1500000&breed=Tabby&publish=false");
        assertEquals(302,result.statusCode(),result.body());
        var row=db.one("SELECT id,is_active FROM products WHERE name=?",name);
        assertEquals(false,row.get("is_active"));
        String link="/admin/products/"+row.get("id");
        var all=get(client,"/admin/products?keyword="+name);
        assertEquals(200,all.statusCode(),all.body());assertTrue(all.body().contains(link));
        assertTrue(get(client,"/admin/products?keyword="+name+"&is_active=false").body().contains(link));
        assertFalse(get(client,"/admin/products?keyword="+name+"&is_active=true").body().contains(link));
        var q=new org.springframework.util.LinkedMultiValueMap<String,String>();q.set("keyword",name);
        assertEquals(0,products.list(q).pagination().totalElements());
        assertEquals(1,products.listAdmin(q).pagination().totalElements());
        var visitor=HttpClient.newHttpClient();
        assertFalse(get(visitor,"/").body().contains(name));
        assertFalse(get(visitor,"/products?keyword="+name).body().contains("/products/"+row.get("id")));
        assertEquals(404,get(visitor,"/products/"+row.get("id")).statusCode());
    }
    @Test void adminAllIncludesPublishedAndDraftProductsWithCorrectPagination() throws Exception {
        String prefix="Both"+UUID.randomUUID();
        intake.createProduct(product(prefix+"Published"),pet(),null,true);
        intake.createProduct(product(prefix+"Draft"),pet(),null,false);
        var q=new org.springframework.util.LinkedMultiValueMap<String,String>();q.set("keyword",prefix);q.set("size","1");
        var all=products.listAdmin(q);
        assertEquals(2,all.pagination().totalElements());assertEquals(2,all.pagination().totalPages());
        assertEquals(1,all.data().size());
        q.set("is_active","true");assertEquals(1,products.listAdmin(q).pagination().totalElements());
        q.set("is_active","false");assertEquals(1,products.listAdmin(q).pagination().totalElements());
    }
    @Test void invalidHealthRollsBackAndRetainsProductAndPetFields() throws Exception {
        var client=loginClient();String name="FailedWebPet"+UUID.randomUUID();
        var result=post(client,"categoryId=1&productType=pet&name="+name+"&price=1500000&stockQuantity=0&breed=RetainedBreed&healthDescription=RetainedHealth&recordType=Checkup&recordDate="+LocalDate.now(ZoneOffset.UTC).plusDays(2));
        assertEquals(200,result.statusCode(),result.body());assertTrue(result.body().contains(name));
        assertTrue(result.body().contains("RetainedBreed"));assertTrue(result.body().contains("RetainedHealth"));
        assertEquals(0,db.count("SELECT COUNT(*) FROM products WHERE name=?",name));
    }
    @Test void createsRegularProductsWithoutPetEvenIfStalePetFieldsAreSubmitted() throws Exception {
        var client=loginClient();
        for(String type:List.of("food","accessory")) {
            String name=type+UUID.randomUUID();
            var result=post(client,"categoryId=1&productType="+type+"&name="+name+"&price=100000&stockQuantity=12&breed=Ignored&recordDate=not-a-date");
            assertEquals(302,result.statusCode(),result.body());
            var row=db.one("SELECT id,stock_quantity,is_active FROM products WHERE name=?",name);
            assertEquals(12,((Number)row.get("stock_quantity")).intValue());assertEquals(true,row.get("is_active"));
            assertEquals(0,db.count("SELECT COUNT(*) FROM pets WHERE product_id=?",row.get("id")));
        }
    }
}
