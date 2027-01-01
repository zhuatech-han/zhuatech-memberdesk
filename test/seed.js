import {client,secret} from './client.js'
const a=client()
await a.login()
await a.cmd('门店设置',{title:'青禾生活馆',address:'湖滨路 16 号 · 一层服务台'})
for(const [i,label] of ['叶彤','程雨晴','杜宁','方远','何一帆','周璐','高晓','温然','许佳宁','江辰','陈曼','林悦'].entries()){
 await new Promise(resolve=>setTimeout(resolve,300))
 const phone='1000000'+String(8000+i)
 if((await a.list('cards',{q:phone})).summary.total)continue
 const {login}=await a.cmd('开卡',{label,phone,password:secret(),tier:['普通卡','银卡','金卡'][i%3]})
 const {id}=(await a.list('cards',{q:login})).rows[0]
 const post=(op,memo,amount,points)=>a.cmd(op,{id,memo,amount,points,ref:crypto.randomUUID()})
 await post('储值','门店收款',[300,500,1000][i%3])
 await post('消费',['手冲咖啡','下午茶双人餐','节日礼盒','早餐套餐'][i%4],['32.50','136','228','48'][i%4])
 if(i%3===2)await post('兑换','帆布袋',null,50)
 if(i===7)await a.cmd('冻结',{id})
}
console.log('模拟档案就绪')
