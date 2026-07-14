一、准备工作：
    1.安装python
    2.cmd/powershell:pip install SimConnect
      无国内镜像，使用官方仓库
    3.手机安装APK
    4.编辑启动脚本
    5.双击运行启动脚本
    6.手机打开软件，授予权限，点击启动按钮
二、启动脚本内容
python gnss_udp_sender.py --host 你手机的IP --port 29900

理论上支持MSFS2024和2020，但是只测试了2024，手机端理论上支持所有使用GPS信息的软件，只测试了高德地图，可用