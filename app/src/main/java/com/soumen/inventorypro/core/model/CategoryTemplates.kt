package com.soumen.inventorypro.core.model

/**
 * Industry-specific 2-level category packs (Main Category -> Sub-Categories).
 * Every pack includes an editable hierarchy and can be applied to any store.
 */
data class IndustryCategoryTemplate(
    val id: String,
    val title: String,
    val iconName: String,
    val subCategories: List<String>
)

object CategoryTemplates {

    const val GENERAL_MAIN = "General / Uncategorized"

    val ALL_TEMPLATES: List<IndustryCategoryTemplate> = listOf(
        IndustryCategoryTemplate(
            id = "kitchen_restaurant",
            title = "Kitchen & Restaurant",
            iconName = "restaurant",
            subCategories = listOf(
                "Spices & Masala",
                "Dry Goods & Grains",
                "Pulses & Lentils",
                "Oil/Ghee & Fats",
                "Dairy & Cheese",
                "Eggs",
                "Meat & Poultry",
                "Fish & Seafood",
                "Fresh Vegetables",
                "Fresh Fruits",
                "Frozen Items",
                "Bakery & Bread",
                "Sauces & Condiments",
                "Beverages & Tea/Coffee",
                "Food Packaging & Disposables",
                "Kitchen Cleaning"
            )
        ),
        IndustryCategoryTemplate(
            id = "grocery_fmcg",
            title = "Grocery & FMCG",
            iconName = "shopping_basket",
            subCategories = listOf(
                "Rice & Atta",
                "Pulses & Dal",
                "Edible Oil & Ghee",
                "Sugar/Salt & Spices",
                "Biscuits & Snacks",
                "Noodles & Ready-to-Eat",
                "Soft Drinks & Juices",
                "Dairy & Ice Cream",
                "Personal Care",
                "Laundry & Dishwash",
                "Baby Care",
                "Pooja & Essentials"
            )
        ),
        IndustryCategoryTemplate(
            id = "electronics_electrical",
            title = "Electronics & Electrical",
            iconName = "electrical_services",
            subCategories = listOf(
                "Amplifiers & Audio",
                "Speakers & Microphones",
                "Wires & Cables",
                "Switches & Sockets",
                "MCB/Fuse & Breakers",
                "LED & Fixtures",
                "Fans & Appliances",
                "Chargers & Adapters",
                "Batteries & Inverters",
                "Solar Panels & Accessories",
                "PCB & Spare Parts",
                "CCTV & Networking"
            )
        ),
        IndustryCategoryTemplate(
            id = "hardware_construction",
            title = "Hardware, Tools & Construction",
            iconName = "construction",
            subCategories = listOf(
                "Cement/Sand & Bricks",
                "Steel/Rods & Sheets",
                "Pipes & Fittings (PVC/CPVC)",
                "Sanitaryware",
                "Paints/Primers & Thinners",
                "Putty & Adhesives",
                "Screws/Nuts & Bolts",
                "Hand Tools",
                "Power Tools & Blades",
                "Locks/Hinges & Hardware",
                "Waterproofing & Chemicals"
            )
        ),
        IndustryCategoryTemplate(
            id = "pharmacy_medical",
            title = "Pharmacy & Medical",
            iconName = "medical_services",
            subCategories = listOf(
                "Tablets & Capsules",
                "Syrups & Suspensions",
                "Injections & IV Fluids",
                "Ointments & Creams",
                "Drops",
                "Surgical & Bandages",
                "Medical Devices",
                "Baby & Mother Care",
                "Supplements & Vitamins",
                "Sanitizers & Disinfectants"
            )
        ),
        IndustryCategoryTemplate(
            id = "apparel_footwear_textiles",
            title = "Apparel, Footwear & Textiles",
            iconName = "checkroom",
            subCategories = listOf(
                "Men's Wear",
                "Women's Wear",
                "Kids & Baby Wear",
                "Ethnic & Festive",
                "Innerwear & Socks",
                "Raw Fabric & Cloth",
                "Tailoring Supplies",
                "Footwear",
                "Bags & Accessories"
            )
        ),
        IndustryCategoryTemplate(
            id = "automobile_spare_parts",
            title = "Automobile & Spare Parts",
            iconName = "directions_car",
            subCategories = listOf(
                "Engine Oil & Lubricants",
                "Filters",
                "Brake Pads & Clutches",
                "Tyres & Tubes",
                "Batteries",
                "Lights/Bulbs & Horns",
                "Cables & Belts",
                "Bearings & Seals",
                "Car Care & Polish",
                "Body Parts & Mirrors"
            )
        ),
        IndustryCategoryTemplate(
            id = "stationery_office_books",
            title = "Stationery, Office & Books",
            iconName = "menu_book",
            subCategories = listOf(
                "Pens/Pencils & Markers",
                "Notebooks & Registers",
                "Printer Paper & A4",
                "Ink/Toner & Cartridges",
                "Files & Folders",
                "Tape/Glue & Scissors",
                "Calculators & Desk Items",
                "Textbooks & Novels"
            )
        ),
        IndustryCategoryTemplate(
            id = "agriculture_farming",
            title = "Agriculture & Farming",
            iconName = "agriculture",
            subCategories = listOf(
                "Seeds",
                "Fertilizers",
                "Pesticides & Insecticides",
                "Animal & Poultry Feed",
                "Irrigation Pipes & Sprinklers",
                "Farm Tools & Sprayers",
                "Organic & Bio Inputs"
            )
        ),
        IndustryCategoryTemplate(
            id = "cosmetics_salon_beauty",
            title = "Cosmetics, Salon & Beauty",
            iconName = "spa",
            subCategories = listOf(
                "Skin Care",
                "Hair Care & Shampoo",
                "Makeup",
                "Perfumes & Deodorants",
                "Salon Equipment & Tools",
                "Waxing & Facial Kits",
                "Hygiene & Towels"
            )
        ),
        IndustryCategoryTemplate(
            id = "sweet_shop_bakery",
            title = "Sweet Shop & Bakery",
            iconName = "bakery_dining",
            subCategories = listOf(
                "Sweets & Mithai",
                "Milk/Paneer & Khoya",
                "Sugar/Jaggery & Syrups",
                "Dry Fruits & Nuts",
                "Flour/Maida & Yeast",
                "Chocolate/Cream & Butter",
                "Cake Bases & Decorations",
                "Sweet Boxes & Packaging"
            )
        ),
        IndustryCategoryTemplate(
            id = "mobile_accessories",
            title = "Mobile & Accessories",
            iconName = "smartphone",
            subCategories = listOf(
                "Smartphones & Feature Phones",
                "Tempered Glass & Screen Guards",
                "Back Covers & Cases",
                "Chargers & Fast Cables",
                "Earphones/TWS & Neckbands",
                "Power Banks",
                "Memory Cards & OTG",
                "Spare Displays & Batteries"
            )
        ),
        IndustryCategoryTemplate(
            id = "furniture_home_decor",
            title = "Furniture & Home Decor",
            iconName = "chair",
            subCategories = listOf(
                "Sofas & Chairs",
                "Beds & Mattresses",
                "Tables & Desks",
                "Wardrobes & Cabinets",
                "Plywood/Laminates & Boards",
                "Curtains & Furnishings",
                "Lighting & Decor",
                "Office Furniture"
            )
        ),
        IndustryCategoryTemplate(
            id = "event_catering_props",
            title = "Event & Catering Props",
            iconName = "celebration",
            subCategories = listOf(
                "Tables/Chairs & Linen",
                "Chafing Dishes & Buffetware",
                "Stage/Truss & Backdrops",
                "Decorative Lights & LED",
                "Flowers & Props",
                "Crockery/Cutlery & Glassware",
                "Sound & Mixer Gear",
                "Tents & Canopies"
            )
        )
    )

    fun findById(id: String): IndustryCategoryTemplate? = ALL_TEMPLATES.firstOrNull { it.id == id }
}
