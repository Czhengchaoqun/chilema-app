#!/bin/bash
# 一键构建并启动两个后端服务：小程序后端(8080) 和 管理后台(8081)
# 用法：./start.sh        启动（会先停掉正在运行的旧服务）
#       ./start.sh lan    启动，并让手机能通过局域网访问（真机调试用）
#       ./start.sh stop   停止
cd "$(dirname "$0")" || exit 1
ROOT="$(pwd)"
mkdir -p logs

# 停掉占用指定端口的本项目服务。
# 按端口找进程而不是只认 pid 文件：这样无论服务是由本脚本、mvn spring-boot:run 还是 IDEA 启动的都能停掉。
# 只停命令行里带本项目标识的进程；端口被别的程序占用时不动它，直接报错退出
stop_port() {
  name="$1"; port="$2"
  for pid in $(lsof -ti "tcp:$port" -sTCP:LISTEN 2>/dev/null); do
    cmd="$(ps -o command= -p "$pid")"
    case "$cmd" in
      *chilema-*|*recipe-*server*|*com.zheng.recipe*|*spring-boot:run*)
        kill "$pid" 2>/dev/null
        # 等旧进程真正退出，否则新服务会因为端口还被占着而启动失败
        for i in $(seq 1 20); do kill -0 "$pid" 2>/dev/null || break; sleep 0.5; done
        kill -0 "$pid" 2>/dev/null && kill -9 "$pid" 2>/dev/null
        echo "已停止 $name (pid $pid)"
        ;;
      *)
        echo "端口 $port 被其他程序占用，无法启动 $name："
        echo "  $cmd"
        exit 1
        ;;
    esac
  done
  rm -f "logs/$name.pid"
}

stop_port chilema-server 8080
stop_port chilema-admin 8081
if [ "$1" = "stop" ]; then
  exit 0
fi

# 真机调试：手机访问不了电脑的 localhost，图片地址要换成电脑在局域网里的 IP
LAN_IP=""
if [ "$1" = "lan" ]; then
  LAN_IP="$(ipconfig getifaddr en0 2>/dev/null || ipconfig getifaddr en1 2>/dev/null)"
  if [ -z "$LAN_IP" ]; then
    echo "没有找到局域网 IP，请确认电脑已连上 Wi-Fi"
    exit 1
  fi
  export UPLOAD_BASE_URL="http://$LAN_IP:8080"
fi

# 必须先停服务再构建：构建会替换 jar 文件，仍在运行的旧服务读到被替换的 jar 后会卡死
echo "1/3 构建全部模块…"
if ! (cd "$ROOT/chilema-backend" && mvn -q -DskipTests install); then
  echo "构建失败，服务没有启动"
  exit 1
fi

# 两个服务都要在各自的模块目录下启动：配置里的数据库和图片目录是相对路径
start() {
  name="$1"; jar="$2"
  cd "$ROOT/chilema-backend/$name" || exit 1
  nohup java -jar "target/$jar" > "$ROOT/logs/$name.log" 2>&1 &
  echo $! > "$ROOT/logs/$name.pid"
  cd "$ROOT" || exit 1
}
echo "2/3 启动小程序后端…"
start chilema-server chilema-server-1.0.0-SNAPSHOT.jar
echo "3/3 启动管理后台…"
start chilema-admin chilema-admin-1.0.0-SNAPSHOT.jar

# 等两个服务都启动完成，或者其中一个启动失败
failed=0
for name in chilema-server chilema-admin; do
  ok=0
  for i in $(seq 1 90); do
    if grep -q "Started .*Application" "logs/$name.log" 2>/dev/null; then ok=1; break; fi
    if grep -q "APPLICATION FAILED TO START" "logs/$name.log" 2>/dev/null; then break; fi
    sleep 1
  done
  if [ "$ok" = 1 ]; then
    echo "  $name 已启动"
  else
    echo "  $name 启动失败，原因见 logs/$name.log"
    failed=1
  fi
done

echo
if [ "$failed" = 0 ]; then
  echo "小程序后端: http://localhost:8080"
  echo "管理后台:   http://localhost:8081   (admin / 123456)"
  if [ -n "$LAN_IP" ]; then
    echo
    echo "真机调试：把 chilema-miniprogram/utils/config.local.js 里的 baseUrl 改成"
    echo "  http://$LAN_IP:8080"
    echo "手机和电脑要连同一个 Wi-Fi。调试完记得把 baseUrl 改回 localhost，并用 ./start.sh 重新启动。"
  fi
fi
echo "日志在 logs/ 目录，停止服务用 ./start.sh stop"
exit $failed
