P='app/src/main/java/com/viitube/proxy/'
def sub(f,a,b):
    s=open(P+f).read(); assert s.count(a)==1,(f,a); open(P+f,'w').write(s.replace(a,b))
f='YoutubeiResponses.java'
sub(f,'''        return new AndroidGuideProto.Root.Items.PivotBarRenderer()
                .addItems(pivotItem("FEwhat_to_watch", "Home", ICON_PIVOT_HOME))''','''        AndroidGuideProto.Root.Items.PivotBarRenderer bar = new AndroidGuideProto.Root.Items.PivotBarRenderer()
                .addItems(pivotItem("FEwhat_to_watch", "Home", ICON_PIVOT_HOME))''')
sub(f,'''                        atLeast1533 ? ICON_PIVOT_EXPLORE : ICON_TAB_TRENDING))
                .addItems(pivotItem("FEsubscriptions", "Subscriptions", ICON_PIVOT_SUBSCRIPTIONS))
                .addItems(pivotItem("FElibrary", "Library", ICON_PIVOT_LIBRARY));
    }''','''                        atLeast1533 ? ICON_PIVOT_EXPLORE : ICON_TAB_TRENDING));
        if (createInClassicPivot(config)) bar.addItems(classicCreateItem());
        return bar
                .addItems(pivotItem("FEsubscriptions", "Subscriptions", ICON_PIVOT_SUBSCRIPTIONS))
                .addItems(pivotItem("FElibrary", "Library",
                        atLeast1533 ? ICON_PIVOT_LIBRARY_1533 : ICON_PIVOT_LIBRARY));
    }

    /** "Add the create button to the pivot bar" (15.33 to 15.49, signed in). */
    static boolean createInClassicPivot(Config config) {
        return config != null && config.getBool("pivot_create", false)
                && AppVersion.current().atLeast(15, 33) && !AppVersion.current().atLeast(16, 1)
                && YouTubeAuth.signedIn();
    }

    /** A plus with no label that opens the same create flow as the top bar's camera. */
    private static AndroidGuideProto.PivotBarItem classicCreateItem() {
        com.viitube.proxy.proto.ProtoWriter endpoint = new com.viitube.proxy.proto.ProtoWriter();
        endpoint.writeBytes(98957793, new byte[0]); // YoutubeiEndpoint.CAMERA_ENDPOINT
        AndroidGuideProto.PivotBarItem.PivotBarItemRenderer item =
                new AndroidGuideProto.PivotBarItem.PivotBarItemRenderer()
                        .setPivotIdentifier("FEuploads")
                        .addTitle(new AndroidGuideProto.TextRuns())
                        .addIcon(new AndroidGuideProto.PivotBarItem.PivotBarItemRenderer.IconContainer()
                                .setIconType(ICON_PIVOT_CREATE_1533));
        item.addRawField(2, endpoint.toByteArray()); // navigationEndpoint
        return new AndroidGuideProto.PivotBarItem().addItem(item);
    }''')
sub(f,'private static AndroidGuideProto.Root.Items.PivotBarRenderer classicPivotBar() {','private static AndroidGuideProto.Root.Items.PivotBarRenderer classicPivotBar(Config config) {')
sub(f,'return classicPivotBar();','return classicPivotBar(config);')
sub(f,'    private static final int ICON_PIVOT_LIBRARY = 410;\n','''    private static final int ICON_PIVOT_LIBRARY = 410;
    private static final int ICON_PIVOT_LIBRARY_1533 = 483; // yt_outline_library_black_24
    private static final int ICON_PIVOT_CREATE_1533 = 732;  // quantum_ic_add_circle_outline_grey600_24
''')
sub('YoutubeiEndpoint.java','boolean showHeaderCamera = !AppVersion.current().atLeast(16, 1)\n                || (config != null && config.getBool("header_create", false));','''boolean showHeaderCamera = (!AppVersion.current().atLeast(16, 1)
                && !YoutubeiResponses.createInClassicPivot(config))
                || (AppVersion.current().atLeast(16, 1) && config != null
                && config.getBool("header_create", false));''')
f='SettingsActivity.java'
sub(f,'    private CheckBox headerCreate;\n','    private CheckBox headerCreate;\n    private CheckBox pivotCreate;\n')
sub(f,'        headerCreate = new CheckBox(this);\n','''        pivotCreate = new CheckBox(this);
        pivotCreate.setText("Add the create button to the pivot bar");
        pivotCreate.setChecked(config.getBool("pivot_create", false));
        option(screen, null, pivotCreate, "15.33.34, signed in: puts a + button in the bottom bar and removes the create icon from the top bar. Restart YouTube twice after changing it.");

        headerCreate = new CheckBox(this);
''')
sub(f,'            config.setBool("header_create", headerCreate.isChecked());\n','            config.setBool("header_create", headerCreate.isChecked());\n            config.setBool("pivot_create", pivotCreate.isChecked());\n')
