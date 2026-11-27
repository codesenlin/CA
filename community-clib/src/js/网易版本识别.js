Plugins.inject(function(o) {
o.name= "网易版版本识别";
o.author = "MC老胡";
o.description = "使命令助手能够识别最新版的我的世界中国版的版本\n该拓展包采用o函数\n所以请不要使用命令助手自带的json编辑器解析\n否则可能会变为空包";
o.uuid = "00f08d42-56fc-4f3e-90fb-4c6ca85456a3";
o.version = [0,0,3];
o.require = [];
o.init =function() {
    NeteaseAdapter.getNeteaseVersion = function(packageName) {
		let c = ctx.getPackageManager().getPackageInfo(packageName, 0).versionCode;
		this.supportWS = c
		if (c >= 840203875) { // 2.2.15.203875
		    return "1.18.0.2"; //未确认
		} else if (c >= 840162567) { // 2.1.5.162567
		    return "1.17.3"; //未确认
		} else if (c >= 840153450) { // 2.0.0.153450
			return "1.17.2";
		} else if (c >= 840146956) { // 1.25.5.146956
			return "1.16.203.2";
		} else if (c >= 840141220) { // 1.24.5.141220
			return "1.16.202.2";
		} else if (c >= 840129766) { // 1.23.5.129766
			return "1.16.201.2";
		} else if (c >= 840122057) { // 1.22.10.122057
			return "1.16.12.2";
		} else if (c >= 840115731) { // 1.21.5.115731
			return "1.16.10.2";
		} else if (c >= 840109731) { // 1.20.5.109731
			return "1.14.32";
		} else if (c >= 840105182) { // 1.19.10.105182
			return "1.14.31";
		} else if (c >= 840099153) { // 1.18.10.99153
			return "1.14.30";
		} else if (c >= 840091142) { // 1.17.5.91142
			return "1.13.4";
		} else if (c >= 840084547) { // 1.16.5.84547
			return "1.13.3";
		} else if (c >= 840075495) { // 1.15.0.75495
			return "1.12.0.28.1";
		} else if (c >= 840068012) { // 1.14.0.68012
			return "1.11.4.2";
		} else if (c >= 840064213) { // 1.13.0.64213
			return "1.9.1.15";
		} else if (c >= 840060355) { // 1.12.4.60355
			return "1.9.0.15";
		} else if (c >= 840055312) { // 1.11.0.55312
			return "1.8.1.1";
		} else if (c >= 840052467) { // 1.10.0.52467
			return "1.7.0.13";
		} else if (c >= 840047903) { // 1.8.0.47903
			return "1.6.2";
		} else if (c >= 840045722) { // 1.7.0.45722
			return "1.5.2";
		} else if (c >= 840043535) { // 1.6.1.43535
			return "1.4.1.5";
		} else if (c >= 840035545) { // 1.0.0.35545
			return "1.2.5.50";
		} else {
			return "1.1.3.52"; //未确认
		}
	}
}
})